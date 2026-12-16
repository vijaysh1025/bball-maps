package dev.bballmaps.presentation.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.AskOutcome
import dev.bballmaps.domain.usecase.AskUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A question that opened a screen. [id] is new for every answer, so the screen starts fresh. */
data class AskNavigation(val id: Int, val question: String, val outcome: AskOutcome)

data class AskUiState(
    val open: Boolean = false,
    val sheet: AskSheetState = AskSheetState(),
)

/**
 * "Ask the chart", from any screen. An answer that opens a screen is sent on [navigation] and
 * closes the sheet; any other answer stays on the sheet.
 */
class AskViewModel(private val askUseCase: AskUseCase) : ViewModel() {
    private val _state = MutableStateFlow(AskUiState())
    val state: StateFlow<AskUiState> = _state.asStateFlow()

    private val _navigation = Channel<AskNavigation>(Channel.BUFFERED)
    val navigation: Flow<AskNavigation> = _navigation.receiveAsFlow()
    private var count = 0

    fun open() = _state.update { it.copy(open = true) }

    fun dismiss() = _state.update { it.copy(open = false) }

    /** [context] describes the screen on show; [gameId] is the game on it, if any. */
    fun ask(question: String, context: String, gameId: String?) {
        _state.update { it.copy(sheet = AskSheetState(loading = true, question = question)) }
        viewModelScope.launch {
            val sheet = when (val r = askUseCase(question, context, gameId)) {
                is AppResult.Failure -> AskSheetState(question = question, error = r.error.message)
                is AppResult.Success -> when (val outcome = r.value) {
                    is AskOutcome.ShowAnswer -> AskSheetState(question = question, answer = outcome.answer)
                    else -> {
                        _navigation.send(AskNavigation(++count, question, outcome))
                        _state.update { it.copy(open = false) }
                        AskSheetState()
                    }
                }
            }
            _state.update { it.copy(sheet = sheet) }
        }
    }
}
