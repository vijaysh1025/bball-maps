package dev.bballmaps.domain

import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.PlayFilter
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.domain.usecase.DescribeGameScreenUseCase
import kotlin.test.Test
import kotlin.test.assertEquals

class DescribeGameScreenUseCaseTest {
    private val describe = DescribeGameScreenUseCase()
    private val game = game(play("a", made = true))

    @Test fun plainScreenIsJustTheGame() =
        assertEquals("Game 401, 2026-12-15: LAL 102 @ BOS 110", describe(game, PlayFilter(), emptySet(), null))

    @Test fun filtersAndHighlightsAreListed() = assertEquals(
        "Game 401, 2026-12-15: LAL 102 @ BOS 110. Screen: player Jayson Tatum (4065648); makes only; " +
            "zones Left corner 3; 2 highlighted plays; after the question \"corner threes\"",
        describe(
            game,
            PlayFilter(playerId = tatum.id, made = true, zones = listOf(ShotZone.LEFT_CORNER_3)),
            setOf("a", "b"),
            "corner threes",
        ),
    )

    @Test fun overtimeAsksForEveryExtraPeriod() {
        assertEquals(listOf(5, 6, 7, 8), ChartFilter(period = 5).periods)
        assertEquals(listOf(2), ChartFilter(period = 2).periods)
        assertEquals(null, ChartFilter().periods)
    }
}
