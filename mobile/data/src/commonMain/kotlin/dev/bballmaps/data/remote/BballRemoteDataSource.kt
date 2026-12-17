package dev.bballmaps.data.remote

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.cache.normalized.FetchPolicy
import com.apollographql.apollo.cache.normalized.api.MemoryCacheFactory
import com.apollographql.apollo.cache.normalized.apolloStore
import com.apollographql.apollo.cache.normalized.fetchPolicy
import com.apollographql.apollo.cache.normalized.normalizedCache
import dev.bballmaps.core.AppError
import dev.bballmaps.data.graphql.AskQuery
import dev.bballmaps.data.graphql.CoachesQuery
import dev.bballmaps.data.graphql.DecideLinkMutation
import dev.bballmaps.data.graphql.GamePlanQuery
import dev.bballmaps.data.graphql.MarkPlanViewedMutation
import dev.bballmaps.data.graphql.MeQuery
import dev.bballmaps.data.graphql.MyPlanQuery
import dev.bballmaps.data.graphql.PendingLinksQuery
import dev.bballmaps.data.graphql.RemoveMyLinkMutation
import dev.bballmaps.data.graphql.RequestLinkMutation
import dev.bballmaps.data.graphql.RequestLoginCodeMutation
import dev.bballmaps.data.graphql.RosterQuery
import dev.bballmaps.data.graphql.SaveAssignmentsMutation
import dev.bballmaps.data.graphql.ScheduledGameQuery
import dev.bballmaps.data.graphql.SignOutMutation
import dev.bballmaps.data.graphql.SubmitPlanMutation
import dev.bballmaps.data.graphql.UpcomingGamesQuery
import dev.bballmaps.data.graphql.RotationQuery
import dev.bballmaps.data.graphql.VerifyLoginCodeMutation
import dev.bballmaps.data.graphql.GameQuery
import dev.bballmaps.data.graphql.GamesQuery
import dev.bballmaps.data.graphql.SearchQuery
import dev.bballmaps.data.graphql.ShotChartQuery
import dev.bballmaps.data.graphql.TeamsQuery
import dev.bballmaps.data.graphql.TopPlayersQuery
import dev.bballmaps.data.graphql.fragment.GameFields
import dev.bballmaps.data.graphql.fragment.LinkFields
import dev.bballmaps.data.graphql.fragment.MeFields
import dev.bballmaps.data.graphql.fragment.PlanFields
import dev.bballmaps.data.graphql.fragment.PlayerFields
import dev.bballmaps.data.graphql.fragment.ScheduledGameFields
import dev.bballmaps.data.graphql.type.AssignmentInput
import dev.bballmaps.data.graphql.type.Role
import dev.bballmaps.data.graphql.type.ShotFilterInput

/** A failed call, already turned into the [AppError] the app shows. */
internal class RemoteException(val error: AppError) : Exception(error.message)

internal fun createApolloClient(baseUrl: String, session: SessionStore): ApolloClient = ApolloClient.Builder()
    .serverUrl("$baseUrl/graphql")
    .addHttpInterceptor(AuthInterceptor(session))
    .normalizedCache(MemoryCacheFactory(maxSizeBytes = 20 * 1024 * 1024))
    .build()

/**
 * The backend's GraphQL API. Returns Apollo's generated types, which never leave the data layer.
 * Results are cached in memory, so revisiting a screen is instant. Failures throw [RemoteException].
 */
internal class BballRemoteDataSource(
    private val apollo: ApolloClient,
    private val baseUrl: String,
    val session: SessionStore,
) {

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

    // --- accounts: never cached, and the cache is cleared whenever the signed-in user changes ---

    suspend fun me(): MeFields? =
        apollo.query(MeQuery()).fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow().me?.meFields

    suspend fun requestLoginCode(email: String): RequestLoginCodeMutation.RequestLoginCode =
        apollo.mutation(RequestLoginCodeMutation(email)).execute().dataOrThrow().requestLoginCode

    suspend fun verifyLoginCode(email: String, code: String): MeFields {
        val r = apollo.mutation(VerifyLoginCodeMutation(email, code)).execute().dataOrThrow().verifyLoginCode
        apollo.apolloStore.clearAll()
        session.token = r.token
        return r.me.meFields
    }

    suspend fun signOut() {
        runCatching { apollo.mutation(SignOutMutation()).execute() }
        session.token = null
        apollo.apolloStore.clearAll()
    }

    suspend fun coaches(teamId: String): List<CoachesQuery.Coach> =
        apollo.query(CoachesQuery(teamId)).fetchPolicy(FetchPolicy.NetworkFirst).execute().dataOrThrow().coaches

    suspend fun requestLink(role: Role, teamId: String, personId: String?, name: String?): LinkFields =
        apollo.mutation(RequestLinkMutation(role, teamId, Optional.presentIfNotNull(personId), Optional.presentIfNotNull(name)))
            .execute().dataOrThrow().requestLink.linkFields

    suspend fun removeMyLink() {
        apollo.mutation(RemoveMyLinkMutation()).execute().dataOrThrow()
        apollo.apolloStore.clearAll()
    }

    suspend fun pendingLinks(): List<LinkFields> =
        apollo.query(PendingLinksQuery()).fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow().pendingLinks.map { it.linkFields }

    suspend fun decideLink(linkId: String, approve: Boolean): LinkFields =
        apollo.mutation(DecideLinkMutation(linkId, approve)).execute().dataOrThrow().decideLink.linkFields

    // --- schedule, rosters and plans: plans always come from the network ---

    suspend fun upcomingGames(teamId: String): List<ScheduledGameFields> =
        apollo.query(UpcomingGamesQuery(teamId)).fetchPolicy(FetchPolicy.NetworkFirst).execute().dataOrThrow()
            .upcomingGames.map { it.scheduledGameFields }

    suspend fun scheduledGame(id: String): ScheduledGameFields =
        apollo.query(ScheduledGameQuery(id)).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow().game?.scheduledGameFields
            ?: throw RemoteException(AppError.NotFound("Game not found"))

    suspend fun rotation(teamId: String): List<RotationQuery.Rotation> =
        apollo.query(RotationQuery(teamId)).fetchPolicy(FetchPolicy.NetworkFirst).execute().dataOrThrow().rotation

    suspend fun roster(teamId: String): List<PlayerFields> =
        apollo.query(RosterQuery(teamId)).fetchPolicy(FetchPolicy.CacheFirst).execute().dataOrThrow().team?.roster
            ?.map { it.playerFields } ?: throw RemoteException(AppError.NotFound("Team not found"))

    suspend fun gamePlan(gameId: String): PlanFields? =
        apollo.query(GamePlanQuery(gameId)).fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow().gamePlan?.planFields

    suspend fun myPlan(gameId: String): PlanFields? =
        apollo.query(MyPlanQuery(gameId)).fetchPolicy(FetchPolicy.NetworkOnly).execute().dataOrThrow().myPlan?.planFields

    suspend fun saveAssignments(gameId: String, assignments: List<AssignmentInput>): PlanFields =
        apollo.mutation(SaveAssignmentsMutation(gameId, assignments)).execute().dataOrThrow().saveAssignments.planFields

    suspend fun submitPlan(gameId: String): PlanFields =
        apollo.mutation(SubmitPlanMutation(gameId)).execute().dataOrThrow().submitPlan.planFields

    suspend fun markPlanViewed(gameId: String): Boolean =
        apollo.mutation(MarkPlanViewedMutation(gameId)).execute().dataOrThrow().markPlanViewed

    private fun <D : Operation.Data> ApolloResponse<D>.dataOrThrow(): D {
        exception?.let { throw RemoteException(AppError.Network("Can't reach the server at $baseUrl (${it.message})")) }
        // graphql-kotlin prefixes resolver errors with "Exception while fetching data (/field) : "
        errors?.firstOrNull()?.let { throw RemoteException(AppError.Server(it.message.substringAfter(") : "))) }
        return data ?: throw RemoteException(AppError.Server("Empty response"))
    }
}
