package dev.bballmaps.data

import dev.bballmaps.data.remote.BballRemoteDataSource
import dev.bballmaps.data.remote.SessionStore
import dev.bballmaps.data.remote.createApolloClient
import dev.bballmaps.data.repository.AccountRepositoryImpl
import dev.bballmaps.data.repository.AskRepositoryImpl
import dev.bballmaps.data.repository.GameRepositoryImpl
import dev.bballmaps.data.repository.LeagueRepositoryImpl
import dev.bballmaps.data.repository.PlanRepositoryImpl
import dev.bballmaps.data.repository.ShotChartRepositoryImpl
import dev.bballmaps.domain.repository.AccountRepository
import dev.bballmaps.domain.repository.AskRepository
import dev.bballmaps.domain.repository.GameRepository
import dev.bballmaps.domain.repository.LeagueRepository
import dev.bballmaps.domain.repository.PlanRepository
import dev.bballmaps.domain.repository.ShotChartRepository

/**
 * The data layer's only way in: the domain's repositories, backed by the GraphQL API at [baseUrl].
 * Apollo and the network stay internal to this module. Make one per app; they share one client.
 */
class DataRepositories(baseUrl: String = defaultServerBaseUrl) {
    private val session = SessionStore()
    private val remote = BballRemoteDataSource(createApolloClient(baseUrl, session), baseUrl, session)

    val league: LeagueRepository = LeagueRepositoryImpl(remote)
    val shotChart: ShotChartRepository = ShotChartRepositoryImpl(remote)
    val game: GameRepository = GameRepositoryImpl(remote)
    val ask: AskRepository = AskRepositoryImpl(remote)
    val account: AccountRepository = AccountRepositoryImpl(remote)
    val plan: PlanRepository = PlanRepositoryImpl(remote)
}
