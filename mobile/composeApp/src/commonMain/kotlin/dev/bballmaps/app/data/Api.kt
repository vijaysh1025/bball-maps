package dev.bballmaps.app.data

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.cache.normalized.FetchPolicy
import com.apollographql.apollo.cache.normalized.api.MemoryCacheFactory
import com.apollographql.apollo.cache.normalized.fetchPolicy
import com.apollographql.apollo.cache.normalized.normalizedCache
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
        apollo.query(TeamsQuery()).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow()

    suspend fun topPlayers(season: Int): List<TopPlayersQuery.TopPlayer> =
        apollo.query(TopPlayersQuery(Optional.present(season))).fetchPolicy(FetchPolicy.CacheFirst)
            .execute().dataOrThrow().topPlayers

    suspend fun search(text: String): SearchQuery.Search =
        apollo.query(SearchQuery(text)).fetchPolicy(FetchPolicy.NetworkFirst).execute().dataOrThrow().search

    suspend fun shotChart(filter: ShotFilterInput): ShotChartQuery.ShotChart =
        apollo.query(ShotChartQuery(filter)).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow().shotChart

    private fun <D : com.apollographql.apollo.api.Operation.Data> com.apollographql.apollo.api.ApolloResponse<D>.dataOrThrow(): D {
        exception?.let { throw ApiException("Can't reach the server at $serverBaseUrl (${it.message})") }
        errors?.firstOrNull()?.let { throw ApiException(it.message) }
        return data ?: throw ApiException("Empty response")
    }
}
