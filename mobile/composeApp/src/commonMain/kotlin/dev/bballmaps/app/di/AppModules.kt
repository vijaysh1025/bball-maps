package dev.bballmaps.app.di

import dev.bballmaps.data.defaultServerBaseUrl
import dev.bballmaps.data.remote.BballRemoteDataSource
import dev.bballmaps.data.remote.createApolloClient
import dev.bballmaps.data.repository.AskRepositoryImpl
import dev.bballmaps.data.repository.GameRepositoryImpl
import dev.bballmaps.data.repository.LeagueRepositoryImpl
import dev.bballmaps.data.repository.ShotChartRepositoryImpl
import dev.bballmaps.domain.repository.AskRepository
import dev.bballmaps.domain.repository.GameRepository
import dev.bballmaps.domain.repository.LeagueRepository
import dev.bballmaps.domain.repository.ShotChartRepository
import dev.bballmaps.domain.usecase.AskUseCase
import dev.bballmaps.domain.usecase.DescribeGameScreenUseCase
import dev.bballmaps.domain.usecase.FilterPlaysUseCase
import dev.bballmaps.domain.usecase.GetGameUseCase
import dev.bballmaps.domain.usecase.GetLeagueUseCase
import dev.bballmaps.domain.usecase.GetRecentGamesUseCase
import dev.bballmaps.domain.usecase.GetShotChartUseCase
import dev.bballmaps.domain.usecase.GetTopPlayersUseCase
import dev.bballmaps.domain.usecase.SearchUseCase
import dev.bballmaps.presentation.ask.AskViewModel
import dev.bballmaps.presentation.chart.ShotChartArgs
import dev.bballmaps.presentation.chart.ShotChartViewModel
import dev.bballmaps.presentation.game.GameViewModel
import dev.bballmaps.presentation.home.HomeViewModel
import dev.bballmaps.presentation.splash.LeagueViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

// The composition root: the only code that knows every layer. Domain and presentation stay
// free of data, and data stays free of presentation.

val dataModule = module {
    single { createApolloClient(defaultServerBaseUrl) }
    single { BballRemoteDataSource(get(), defaultServerBaseUrl) }
    single<LeagueRepository> { LeagueRepositoryImpl(get()) }
    single<ShotChartRepository> { ShotChartRepositoryImpl(get()) }
    single<GameRepository> { GameRepositoryImpl(get()) }
    single<AskRepository> { AskRepositoryImpl(get()) }
}

val domainModule = module {
    factory { GetLeagueUseCase(get()) }
    factory { GetTopPlayersUseCase(get()) }
    factory { SearchUseCase(get()) }
    factory { GetShotChartUseCase(get()) }
    factory { GetRecentGamesUseCase(get()) }
    factory { GetGameUseCase(get()) }
    factory { FilterPlaysUseCase() }
    factory { DescribeGameScreenUseCase() }
    factory { AskUseCase(get()) }
}

val presentationModule = module {
    viewModelOf(::LeagueViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::AskViewModel)
    viewModel { (args: ShotChartArgs) -> ShotChartViewModel(args, get(), get()) }
    viewModel { (gameId: String) -> GameViewModel(gameId, get(), get(), get()) }
}

/** Starts Koin once per process; safe to call again (an Activity can be recreated). */
fun initKoin() {
    if (KoinPlatform.getKoinOrNull() != null) return
    startKoin { modules(dataModule, domainModule, presentationModule) }
}
