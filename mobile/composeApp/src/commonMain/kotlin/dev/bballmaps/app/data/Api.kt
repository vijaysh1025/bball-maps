package dev.bballmaps.app.data

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.cache.normalized.FetchPolicy
import com.apollographql.apollo.cache.normalized.api.MemoryCacheFactory
import com.apollographql.apollo.cache.normalized.fetchPolicy
import com.apollographql.apollo.cache.normalized.normalizedCache
import dev.bballmaps.app.graphql.AskQuery
import dev.bballmaps.app.graphql.GameQuery
import dev.bballmaps.app.graphql.GamesQuery
import dev.bballmaps.app.graphql.SearchQuery
import dev.bballmaps.app.graphql.ShotChartQuery
import dev.bballmaps.app.graphql.TeamsQuery
import dev.bballmaps.app.graphql.TopPlayersQuery
import dev.bballmaps.app.graphql.type.ShotFilterInput

/** Base URL of the local backend; differs per platform (emulator vs simulator). */
expect val serverBaseUrl: String

class ApiException(message: String) : Exception(message)

/** Thin wrapper over Apollo. Results are cached in memory, so revisiting a screen is instant. */
class Api(baseUrl: String = serverBaseUrl) {
    private val apollo = ApolloClient.Builder()
        .serverUrl("$baseUrl/graphql")
        .normalizedCache(MemoryCacheFactory(maxSizeBytes = 20 * 1024 * 1024))
        .build()

    suspend fun teams(): TeamsQuery.Data =
        apollo.query(TeamsQuery()).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrError()

    suspend fun topPlayers(season: Int): List<TopPlayersQuery.TopPlayer> =
        apollo.query(TopPlayersQuery(Optional.present(season))).fetchPolicy(FetchPolicy.CacheFirst)
            .execute().dataOrError().topPlayers

    suspend fun search(text: String): SearchQuery.Search =
        apollo.query(SearchQuery(text)).fetchPolicy(FetchPolicy.NetworkFirst).execute().dataOrError().search

    suspend fun shotChart(filter: ShotFilterInput): ShotChartQuery.ShotChart =
        apollo.query(ShotChartQuery(filter)).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrError().shotChart

    /** Recent games for a team or a player, newest first. */
    suspend fun games(season: Int, teamId: String?, playerId: String?): List<GamesQuery.Game> =
        apollo.query(GamesQuery(Optional.present(season), Optional.presentIfNotNull(teamId), Optional.presentIfNotNull(playerId)))
            .fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrError().games

    suspend fun game(id: String): GameQuery.Game =
        apollo.query(GameQuery(id)).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrError().game
            ?: throw ApiException("Game not found")

    /**
     * Ask anything: the answer says which screen to open and what to show there.
     * Not cached, because the same question can follow a different screen.
     */
    suspend fun ask(question: String, context: String?, gameId: String?): AskQuery.Ask =
        apollo.query(AskQuery(question, Optional.presentIfNotNull(context), Optional.presentIfNotNull(gameId)))
            .fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrError().ask

    private fun <D : com.apollographql.apollo.api.Operation.Data> com.apollographql.apollo.api.ApolloResponse<D>.dataOrError(): D {
        exception?.let { throw ApiException("Can't reach the server at $serverBaseUrl (${it.message})") }
        // graphql-kotlin prefixes resolver errors with "Exception while fetching data (/field) : "
        errors?.firstOrNull()?.let { throw ApiException(it.message.substringAfter(") : ")) }
        return data ?: throw ApiException("Empty response")
    }
}
