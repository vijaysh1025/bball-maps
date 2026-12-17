package dev.bballmaps.data.repository

import dev.bballmaps.core.AppError
import dev.bballmaps.core.AppResult
import dev.bballmaps.data.mapper.shotFilterInput
import dev.bballmaps.data.mapper.toGql
import dev.bballmaps.data.mapper.toDomain
import dev.bballmaps.data.remote.BballRemoteDataSource
import dev.bballmaps.data.remote.RemoteException
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.AskReply
import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.Coach
import dev.bballmaps.domain.model.CodeRequest
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.model.Me
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.RotationPlayer
import dev.bballmaps.domain.model.Role
import dev.bballmaps.domain.model.ScheduledGame
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.League
import dev.bballmaps.domain.model.PlayerVolume
import dev.bballmaps.domain.model.SearchResults
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.repository.AccountRepository
import dev.bballmaps.domain.repository.AskRepository
import dev.bballmaps.domain.repository.PlanRepository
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

internal class AccountRepositoryImpl(private val remote: BballRemoteDataSource) : AccountRepository {
    override fun hasSession(): Boolean = remote.session.token != null

    override suspend fun requestCode(email: String): AppResult<CodeRequest> = remoteCall {
        CodeRequest(remote.requestLoginCode(email).devCode)
    }

    override suspend fun verifyCode(email: String, code: String): AppResult<Me> = remoteCall {
        remote.verifyLoginCode(email, code).toDomain()
    }

    override suspend fun me(): AppResult<Me?> = remoteCall {
        // an unknown or expired token reads as signed out: forget it
        remote.me()?.toDomain().also { if (it == null) remote.session.token = null }
    }

    override suspend fun signOut(): AppResult<Unit> = remoteCall { remote.signOut() }

    override suspend fun coaches(teamId: String): AppResult<List<Coach>> = remoteCall {
        remote.coaches(teamId).map { Coach(it.id, it.fullName) }
    }

    override suspend fun requestLink(role: Role, teamId: String, personId: String?, name: String?): AppResult<AccountLink> =
        remoteCall { remote.requestLink(role.toGql(), teamId, personId, name).toDomain() }

    override suspend fun removeMyLink(): AppResult<Unit> = remoteCall { remote.removeMyLink() }

    override suspend fun pendingLinks(): AppResult<List<AccountLink>> = remoteCall { remote.pendingLinks().map { it.toDomain() } }

    override suspend fun decideLink(linkId: String, approve: Boolean): AppResult<AccountLink> =
        remoteCall { remote.decideLink(linkId, approve).toDomain() }
}

internal class PlanRepositoryImpl(private val remote: BballRemoteDataSource) : PlanRepository {
    override suspend fun upcomingGames(teamId: String): AppResult<List<ScheduledGame>> =
        remoteCall { remote.upcomingGames(teamId).map { it.toDomain() } }

    override suspend fun game(gameId: String): AppResult<ScheduledGame> = remoteCall { remote.scheduledGame(gameId).toDomain() }

    override suspend fun roster(teamId: String): AppResult<List<Player>> = remoteCall { remote.roster(teamId).map { it.toDomain() } }

    override suspend fun rotation(teamId: String): AppResult<List<RotationPlayer>> =
        remoteCall { remote.rotation(teamId).map { it.toDomain() } }

    override suspend fun coachPlan(gameId: String): AppResult<GamePlan?> = remoteCall { remote.gamePlan(gameId)?.toDomain() }

    override suspend fun saveAssignments(gameId: String, assignments: List<AssignmentDraft>): AppResult<GamePlan> =
        remoteCall { remote.saveAssignments(gameId, assignments.map { it.toGql() }).toDomain() }

    override suspend fun submitPlan(gameId: String): AppResult<GamePlan> = remoteCall { remote.submitPlan(gameId).toDomain() }

    override suspend fun playerPlan(gameId: String): AppResult<GamePlan?> = remoteCall { remote.myPlan(gameId)?.toDomain() }

    override suspend fun markPlanViewed(gameId: String): AppResult<Boolean> = remoteCall { remote.markPlanViewed(gameId) }
}
