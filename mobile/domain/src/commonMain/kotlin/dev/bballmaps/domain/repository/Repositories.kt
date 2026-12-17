package dev.bballmaps.domain.repository

import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.AskReply
import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.Coach
import dev.bballmaps.domain.model.CodeRequest
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.League
import dev.bballmaps.domain.model.Me
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.PlayerVolume
import dev.bballmaps.domain.model.Role
import dev.bballmaps.domain.model.RotationPlayer
import dev.bballmaps.domain.model.ScheduledGame
import dev.bballmaps.domain.model.SearchResults
import dev.bballmaps.domain.model.ShotChart

/** Teams, players and search. */
interface LeagueRepository {
    suspend fun getLeague(): AppResult<League>
    suspend fun getTopPlayers(season: Int): AppResult<List<PlayerVolume>>
    suspend fun search(query: String): AppResult<SearchResults>
}

interface ShotChartRepository {
    /** Regular-season shots for [target], narrowed by [filter]. */
    suspend fun getShotChart(target: ChartTarget, season: Int, filter: ChartFilter): AppResult<ShotChart>
}

interface GameRepository {
    /** Recent games, newest first. Pass a team or a player to get only theirs. */
    suspend fun getRecentGames(season: Int, teamId: String?, playerId: String?): AppResult<List<GameSummary>>
    suspend fun getGame(id: String): AppResult<Game>
}

interface AskRepository {
    /** Asks the server a plain-English question. [context] describes the screen it was asked from. */
    suspend fun ask(question: String, context: String?, gameId: String?): AppResult<AskReply>
}

/** Signing in and linking the account to a real coach or player. The session token is kept by the data layer. */
interface AccountRepository {
    /** True when a session token is stored (it may still turn out to be expired). */
    fun hasSession(): Boolean
    suspend fun requestCode(email: String): AppResult<CodeRequest>
    suspend fun verifyCode(email: String, code: String): AppResult<Me>
    /** The signed-in user, or null when signed out or the session expired. */
    suspend fun me(): AppResult<Me?>
    suspend fun signOut(): AppResult<Unit>
    suspend fun coaches(teamId: String): AppResult<List<Coach>>
    suspend fun requestLink(role: Role, teamId: String, personId: String?, name: String?): AppResult<AccountLink>
    suspend fun removeMyLink(): AppResult<Unit>
    suspend fun pendingLinks(): AppResult<List<AccountLink>>
    suspend fun decideLink(linkId: String, approve: Boolean): AppResult<AccountLink>
}

/** Schedules, rosters and game plans. */
interface PlanRepository {
    /** [teamId]'s games that have not finished, soonest first. */
    suspend fun upcomingGames(teamId: String): AppResult<List<ScheduledGame>>
    suspend fun game(gameId: String): AppResult<ScheduledGame>
    suspend fun roster(teamId: String): AppResult<List<Player>>
    /** [teamId]'s roster, most-used first, with recent starts and minutes. */
    suspend fun rotation(teamId: String): AppResult<List<RotationPlayer>>
    /** The coach's plan, or null before it is first saved. */
    suspend fun coachPlan(gameId: String): AppResult<GamePlan?>
    suspend fun saveAssignments(gameId: String, assignments: List<AssignmentDraft>): AppResult<GamePlan>
    suspend fun submitPlan(gameId: String): AppResult<GamePlan>
    /** The submitted plan for the player's team, or null if there is none yet. */
    suspend fun playerPlan(gameId: String): AppResult<GamePlan?>
    suspend fun markPlanViewed(gameId: String): AppResult<Boolean>
}
