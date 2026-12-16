package dev.bballmaps.domain.usecase

import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.model.TargetKind
import dev.bballmaps.domain.repository.GameRepository
import dev.bballmaps.domain.repository.ShotChartRepository

class GetShotChartUseCase(private val repository: ShotChartRepository) {
    suspend operator fun invoke(target: ChartTarget, season: Int, filter: ChartFilter): AppResult<ShotChart> =
        repository.getShotChart(target, season, filter)
}

/** The latest games of a team or a player, newest first. */
class GetRecentGamesUseCase(private val repository: GameRepository) {
    suspend operator fun invoke(target: ChartTarget, season: Int): AppResult<List<GameSummary>> =
        repository.getRecentGames(
            season,
            teamId = target.id.takeIf { target.kind == TargetKind.TEAM },
            playerId = target.id.takeIf { target.kind == TargetKind.PLAYER },
        )
}
