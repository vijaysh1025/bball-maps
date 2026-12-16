package dev.bballmaps.domain.usecase

import dev.bballmaps.core.AppResult
import dev.bballmaps.core.map
import dev.bballmaps.domain.model.AskOutcome
import dev.bballmaps.domain.model.AskReply
import dev.bballmaps.domain.model.AskScreen
import dev.bballmaps.domain.model.toChartTarget
import dev.bballmaps.domain.repository.AskRepository

/**
 * "Ask the chart": sends the question and decides what the app does with the reply. A reply that
 * names a screen without what that screen needs (a chart with no team, a game with no id) stays
 * on the sheet as words.
 */
class AskUseCase(private val repository: AskRepository) {
    suspend operator fun invoke(question: String, context: String?, gameId: String?): AppResult<AskOutcome> =
        repository.ask(question, context, gameId).map(::outcome)

    internal fun outcome(r: AskReply): AskOutcome {
        val note = r.answer
        val target = when (r.screen) {
            AskScreen.TEAM -> r.team?.toChartTarget()
            AskScreen.PLAYER -> r.player?.toChartTarget()
            else -> null
        }
        return when {
            target != null -> AskOutcome.OpenChart(target, r.chartFilter, r.view, note)
            r.screen == AskScreen.GAME && r.gameId != null -> AskOutcome.OpenGame(r.gameId, r.gameAnswer, note)
            else -> AskOutcome.ShowAnswer(note.ifBlank { NO_CHART })
        }
    }

    companion object {
        const val NO_CHART = "I couldn't find a chart for that."
    }
}
