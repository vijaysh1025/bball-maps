package dev.bballmaps.domain

import dev.bballmaps.core.AppError
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.AskOutcome
import dev.bballmaps.domain.model.AskReply
import dev.bballmaps.domain.model.AskScreen
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartView
import dev.bballmaps.domain.model.GameAnswer
import dev.bballmaps.domain.model.TargetKind
import dev.bballmaps.domain.repository.AskRepository
import dev.bballmaps.domain.usecase.AskUseCase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class AskUseCaseTest {
    private fun reply(screen: AskScreen, answer: String = "Here you go") = AskReply(
        answer = answer, screen = screen, team = null, player = null, gameId = null,
        chartFilter = ChartFilter(made = true, period = 4), view = ChartView.ZONES, gameAnswer = null,
    )

    private fun useCase(result: AppResult<AskReply>) = AskUseCase(object : AskRepository {
        override suspend fun ask(question: String, context: String?, gameId: String?) = result
    })

    private val ask = useCase(AppResult.Failure(AppError.Network("unused")))

    @Test fun teamOpensItsChartWithFilters() {
        val o = assertIs<AskOutcome.OpenChart>(ask.outcome(reply(AskScreen.TEAM).copy(team = celtics)))
        assertEquals(TargetKind.TEAM, o.target.kind)
        assertEquals("Boston Celtics", o.target.title)
        assertEquals(ChartFilter(made = true, period = 4), o.filter)
        assertEquals(ChartView.ZONES, o.view)
        assertEquals("Here you go", o.note)
    }

    @Test fun playerSubtitleNamesTeamPositionJersey() {
        val o = assertIs<AskOutcome.OpenChart>(ask.outcome(reply(AskScreen.PLAYER).copy(player = tatum)))
        assertEquals("BOS · SF · #0", o.target.subtitle)
    }

    @Test fun chartWithoutTargetStaysOnSheet() {
        assertEquals(AskOutcome.ShowAnswer("Here you go"), ask.outcome(reply(AskScreen.TEAM)))
        assertEquals(AskOutcome.ShowAnswer(AskUseCase.NO_CHART), ask.outcome(reply(AskScreen.HOME, answer = " ")))
    }

    @Test fun gameNeedsAnId() {
        assertIs<AskOutcome.ShowAnswer>(ask.outcome(reply(AskScreen.GAME)))
        val ga = GameAnswer("Every three", null, null, true, emptyList(), 3, emptyList(), listOf("p1"), null)
        val o = assertIs<AskOutcome.OpenGame>(ask.outcome(reply(AskScreen.GAME).copy(gameId = "401", gameAnswer = ga)))
        assertEquals("401", o.gameId)
        assertEquals(3, o.gameAnswer?.filter?.pointsAttempted)
    }

    @Test fun failurePassesThrough() = runTest {
        val error = AppError.Server("Claude is busy")
        assertEquals(AppResult.Failure(error), useCase(AppResult.Failure(error))("q", null, null))
    }
}
