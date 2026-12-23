package dev.bballmaps.app.di

import dev.bballmaps.data.DataRepositories
import dev.bballmaps.domain.repository.AccountRepository
import dev.bballmaps.domain.repository.AskRepository
import dev.bballmaps.domain.repository.PlanRepository
import dev.bballmaps.domain.repository.GameRepository
import dev.bballmaps.domain.repository.LeagueRepository
import dev.bballmaps.domain.repository.ShotChartRepository
import dev.bballmaps.domain.usecase.AskUseCase
import dev.bballmaps.domain.usecase.DecideLinkUseCase
import dev.bballmaps.domain.usecase.GetAccessUseCase
import dev.bballmaps.domain.usecase.GetCoachPlanUseCase
import dev.bballmaps.domain.usecase.GetCoachesUseCase
import dev.bballmaps.domain.usecase.GetPendingLinksUseCase
import dev.bballmaps.domain.usecase.GetRosterUseCase
import dev.bballmaps.domain.usecase.GetScheduledGameUseCase
import dev.bballmaps.domain.usecase.GetUpcomingGamesUseCase
import dev.bballmaps.domain.usecase.OpenPlayerPlanUseCase
import dev.bballmaps.domain.usecase.PeekPlayerPlanUseCase
import dev.bballmaps.domain.usecase.RemoveMyLinkUseCase
import dev.bballmaps.domain.usecase.RequestCodeUseCase
import dev.bballmaps.domain.usecase.RequestLinkUseCase
import dev.bballmaps.domain.usecase.SaveAssignmentsUseCase
import dev.bballmaps.domain.usecase.SignOutUseCase
import dev.bballmaps.domain.usecase.SubmitPlanUseCase
import dev.bballmaps.domain.usecase.SuggestAssignmentsUseCase
import dev.bballmaps.domain.usecase.VerifyCodeUseCase
import dev.bballmaps.domain.usecase.DescribeGameScreenUseCase
import dev.bballmaps.domain.usecase.FilterPlaysUseCase
import dev.bballmaps.domain.usecase.GetGameUseCase
import dev.bballmaps.domain.usecase.GetLeagueUseCase
import dev.bballmaps.domain.usecase.GetRecentGamesUseCase
import dev.bballmaps.domain.usecase.GetShotChartUseCase
import dev.bballmaps.domain.usecase.GetTopPlayersUseCase
import dev.bballmaps.domain.usecase.SearchUseCase
import dev.bballmaps.presentation.ask.AskViewModel
import dev.bballmaps.presentation.auth.LinkAccountViewModel
import dev.bballmaps.presentation.auth.SessionViewModel
import dev.bballmaps.presentation.auth.SignInViewModel
import dev.bballmaps.presentation.chart.ShotChartArgs
import dev.bballmaps.presentation.chart.ShotChartViewModel
import dev.bballmaps.presentation.coach.AssignmentsArgs
import dev.bballmaps.presentation.coach.AssignmentsViewModel
import dev.bballmaps.presentation.coach.CoachHomeViewModel
import dev.bballmaps.presentation.coach.GamePrepViewModel
import dev.bballmaps.presentation.coach.PlanMonitorViewModel
import dev.bballmaps.presentation.game.GameViewModel
import dev.bballmaps.presentation.home.HomeViewModel
import dev.bballmaps.presentation.player.PlayerHomeArgs
import dev.bballmaps.presentation.player.PlayerHomeViewModel
import dev.bballmaps.presentation.player.PlayerPlanViewModel
import dev.bballmaps.presentation.splash.LeagueViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

// The composition root: the only code that knows every layer. Domain and presentation stay
// free of data, and data stays free of presentation.

val dataModule = module {
    single { DataRepositories() }
    single<LeagueRepository> { get<DataRepositories>().league }
    single<ShotChartRepository> { get<DataRepositories>().shotChart }
    single<GameRepository> { get<DataRepositories>().game }
    single<AskRepository> { get<DataRepositories>().ask }
    single<AccountRepository> { get<DataRepositories>().account }
    single<PlanRepository> { get<DataRepositories>().plan }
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
    factory { GetAccessUseCase(get()) }
    factory { RequestCodeUseCase(get()) }
    factory { VerifyCodeUseCase(get()) }
    factory { SignOutUseCase(get()) }
    factory { GetCoachesUseCase(get()) }
    factory { RequestLinkUseCase(get()) }
    factory { RemoveMyLinkUseCase(get()) }
    factory { GetPendingLinksUseCase(get()) }
    factory { DecideLinkUseCase(get()) }
    factory { GetUpcomingGamesUseCase(get()) }
    factory { GetScheduledGameUseCase(get()) }
    factory { GetRosterUseCase(get()) }
    factory { GetCoachPlanUseCase(get()) }
    factory { SaveAssignmentsUseCase(get()) }
    factory { SubmitPlanUseCase(get()) }
    factory { SuggestAssignmentsUseCase(get()) }
    factory { OpenPlayerPlanUseCase(get()) }
    factory { PeekPlayerPlanUseCase(get()) }
}

val presentationModule = module {
    viewModelOf(::LeagueViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::AskViewModel)
    viewModel { (args: ShotChartArgs) -> ShotChartViewModel(args, get(), get(), get()) }
    viewModelOf(::SessionViewModel)
    viewModelOf(::SignInViewModel)
    viewModelOf(::LinkAccountViewModel)
    viewModel { (teamId: String) -> CoachHomeViewModel(teamId, get(), get(), get()) }
    viewModel { (gameId: String) -> GamePrepViewModel(gameId, get(), get()) }
    viewModel { (args: AssignmentsArgs) -> AssignmentsViewModel(args, get(), get(), get(), get(), get()) }
    viewModel { (gameId: String) -> PlanMonitorViewModel(gameId, get()) }
    viewModel { (args: PlayerHomeArgs) -> PlayerHomeViewModel(args, get(), get(), get()) }
    viewModel { (gameId: String) -> PlayerPlanViewModel(gameId, get()) }
    viewModel { (gameId: String) -> GameViewModel(gameId, get(), get(), get()) }
}

/** Starts Koin once per process; safe to call again (an Activity can be recreated). */
fun initKoin() {
    if (KoinPlatform.getKoinOrNull() != null) return
    startKoin { modules(dataModule, domainModule, presentationModule) }
}
