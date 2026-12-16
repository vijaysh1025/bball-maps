package dev.bballmaps.data.repository

import dev.bballmaps.core.AppError
import dev.bballmaps.core.AppResult
import dev.bballmaps.data.mapper.shotFilterInput
import dev.bballmaps.data.mapper.toDomain
import dev.bballmaps.data.remote.BballRemoteDataSource
import dev.bballmaps.data.remote.RemoteException
import dev.bballmaps.domain.model.AskReply
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.League
import dev.bballmaps.domain.model.PlayerVolume
import dev.bballmaps.domain.model.SearchResults
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.repository.AskRepository
import dev.bballmaps.domain.repository.GameRepository
import dev.bballmaps.domain.repository.LeagueRepository
import dev.bballmaps.domain.repository.ShotChartRepository
import kotlin.coroutines.cancellation.CancellationException

/** Runs a remote call and maps it to a domain model, turning every failure into an [AppError]. */
internal suspend fun <T> remoteCall(block: suspend () -> T): AppResult<T> = try {
    AppResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: RemoteException) {
    AppResult.Failure(e.error)
} catch (e: Exception) {
    AppResult.Failure(AppError.Server(e.message ?: "Something went wrong"))
}

internal class LeagueRepositoryImpl(private val remote: BballRemoteDataSource) : LeagueRepository {
    override suspend fun getLeague(): AppResult<League> = remoteCall {
        val data = remote.teams()
        League(data.currentSeason, data.teams.map { it.teamFields.toDomain() })
    }

    override suspend fun getTopPlayers(season: Int): AppResult<List<PlayerVolume>> = remoteCall {
        remote.topPlayers(season).map { it.toDomain() }
    }

    override suspend fun search(query: String): AppResult<SearchResults> = remoteCall {
        val s = remote.search(query)
        SearchResults(s.teams.map { it.teamFields.toDomain() }, s.players.map { it.playerFields.toDomain() })
    }
}

internal class ShotChartRepositoryImpl(private val remote: BballRemoteDataSource) : ShotChartRepository {
    override suspend fun getShotChart(target: ChartTarget, season: Int, filter: ChartFilter): AppResult<ShotChart> = remoteCall {
        remote.shotChart(shotFilterInput(target, season, filter)).toDomain()
    }
}

internal class GameRepositoryImpl(private val remote: BballRemoteDataSource) : GameRepository {
    override suspend fun getRecentGames(season: Int, teamId: String?, playerId: String?): AppResult<List<GameSummary>> = remoteCall {
        remote.games(season, teamId, playerId).map { it.toDomain() }
    }

    override suspend fun getGame(id: String): AppResult<Game> = remoteCall { remote.game(id).toDomain() }
}

internal class AskRepositoryImpl(private val remote: BballRemoteDataSource) : AskRepository {
    override suspend fun ask(question: String, context: String?, gameId: String?): AppResult<AskReply> = remoteCall {
        remote.ask(question, context, gameId).toDomain()
    }
}
