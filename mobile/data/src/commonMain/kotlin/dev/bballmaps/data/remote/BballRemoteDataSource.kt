package dev.bballmaps.data.remote

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.cache.normalized.FetchPolicy
import com.apollographql.apollo.cache.normalized.api.MemoryCacheFactory
import com.apollographql.apollo.cache.normalized.fetchPolicy
import com.apollographql.apollo.cache.normalized.normalizedCache
import dev.bballmaps.core.AppError
import dev.bballmaps.data.graphql.AskQuery
import dev.bballmaps.data.graphql.GameQuery
import dev.bballmaps.data.graphql.GamesQuery
import dev.bballmaps.data.graphql.SearchQuery
import dev.bballmaps.data.graphql.ShotChartQuery
import dev.bballmaps.data.graphql.TeamsQuery
import dev.bballmaps.data.graphql.TopPlayersQuery
import dev.bballmaps.data.graphql.fragment.GameFields
import dev.bballmaps.data.graphql.type.ShotFilterInput

/** A failed call, already turned into the [AppError] the app shows. */
internal class RemoteException(val error: AppError) : Exception(error.message)

internal fun createApolloClient(baseUrl: String): ApolloClient = ApolloClient.Builder()
    .serverUrl("$baseUrl/graphql")
    .normalizedCache(MemoryCacheFactory(maxSizeBytes = 20 * 1024 * 1024))
    .build()

/**
 * The backend's GraphQL API. Returns Apollo's generated types, which never leave the data layer.
 * Results are cached in memory, so revisiting a screen is instant. Failures throw [RemoteException].
 */
internal class BballRemoteDataSource(private val apollo: ApolloClient, private val baseUrl: String) {

    suspend fun teams(): TeamsQuery.Data =
        apollo.query(TeamsQuery()).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow()

    suspend fun topPlayers(season: Int): List<TopPlayersQuery.TopPlayer> =
        apollo.query(TopPlayersQuery(Optional.present(season))).fetchPolicy(FetchPolicy.CacheFirst)
            .execute().dataOrThrow().topPlayers

    suspend fun search(text: String): SearchQuery.Search =
        apollo.query(SearchQuery(text)).fetchPolicy(FetchPolicy.NetworkFirst).execute().dataOrThrow().search

    suspend fun shotChart(filter: ShotFilterInput): ShotChartQuery.ShotChart =
        apollo.query(ShotChartQuery(filter)).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow().shotChart

    /** Recent games for a team or a player, newest first. */
    suspend fun games(season: Int, teamId: String?, playerId: String?): List<GameFields> =
        apollo.query(GamesQuery(Optional.present(season), Optional.presentIfNotNull(teamId), Optional.presentIfNotNull(playerId)))
            .fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow().games.map { it.gameFields }

    suspend fun game(id: String): GameQuery.Game =
        apollo.query(GameQuery(id)).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow().game
            ?: throw RemoteException(AppError.NotFound("Game not found"))

    /**
     * Ask anything: the answer says which screen to open and what to show there.
     * Not cached, because the same question can follow a different screen.
     */
    suspend fun ask(question: String, context: String?, gameId: String?): AskQuery.Ask =
        apollo.query(AskQuery(question, Optional.presentIfNotNull(context), Optional.presentIfNotNull(gameId)))
            .fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow().ask

    private fun <D : Operation.Data> ApolloResponse<D>.dataOrThrow(): D {
        exception?.let { throw RemoteException(AppError.Network("Can't reach the server at $baseUrl (${it.message})")) }
        // graphql-kotlin prefixes resolver errors with "Exception while fetching data (/field) : "
        errors?.firstOrNull()?.let { throw RemoteException(AppError.Server(it.message.substringAfter(") : "))) }
        return data ?: throw RemoteException(AppError.Server("Empty response"))
    }
}
