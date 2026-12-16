package dev.bballmaps.domain.repository

import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.AskReply
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.League
import dev.bballmaps.domain.model.PlayerVolume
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
