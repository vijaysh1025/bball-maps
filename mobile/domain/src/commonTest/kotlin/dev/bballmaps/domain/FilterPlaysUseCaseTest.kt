package dev.bballmaps.domain

import dev.bballmaps.domain.model.HomeAway
import dev.bballmaps.domain.model.PlayFilter
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.domain.usecase.FilterPlaysUseCase
import kotlin.test.Test
import kotlin.test.assertEquals

class FilterPlaysUseCaseTest {
    private val filter = FilterPlaysUseCase()
    private val game = game(
        play("make2", made = true),
        play("miss3", made = false, points = 3, zone = ShotZone.ABOVE_BREAK_3),
        play("rebound"),
        play("lakers", teamId = lakers.id, athleteId = "lebron", athleteName = "LeBron James", made = true),
        play("ot", period = 6, made = true, points = 3, zone = ShotZone.LEFT_CORNER_3),
    )

    private fun ids(f: PlayFilter) = filter(game, f).map { it.id }

    @Test fun emptyFilterKeepsEveryPlay() = assertEquals(game.plays.map { it.id }, ids(PlayFilter()))

    @Test fun teamUsesHomeOrAway() {
        assertEquals(listOf("lakers"), ids(PlayFilter(team = HomeAway.AWAY)))
        assertEquals(listOf("make2", "miss3", "rebound", "ot"), ids(PlayFilter(team = HomeAway.HOME)))
    }

    @Test fun madeKeepsOnlyShots() {
        assertEquals(listOf("make2", "lakers", "ot"), ids(PlayFilter(made = true)))
        assertEquals(listOf("miss3"), ids(PlayFilter(made = false)))
    }

    @Test fun shotsOnlyDropsOtherPlays() = assertEquals(listOf("make2", "miss3", "lakers", "ot"), ids(PlayFilter(shotsOnly = true)))

    @Test fun periodFiveMeansAnyOvertime() = assertEquals(listOf("ot"), ids(PlayFilter(periods = listOf(5))))

    @Test fun pointsAndZones() {
        assertEquals(listOf("miss3", "ot"), ids(PlayFilter(pointsAttempted = 3)))
        assertEquals(listOf("ot"), ids(PlayFilter(zones = listOf(ShotZone.LEFT_CORNER_3))))
    }

    @Test fun player() = assertEquals(listOf("lakers"), ids(PlayFilter(playerId = "lebron")))

    @Test fun playersAreDistinctAndSorted() =
        assertEquals(listOf("Jayson Tatum", "LeBron James"), game.players.map { it.name })
}
