package dev.bballmaps.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bballmaps.designsystem.AppTheme
import dev.bballmaps.domain.model.Access
import dev.bballmaps.domain.model.AskOutcome
import dev.bballmaps.domain.model.toChartTarget
import dev.bballmaps.presentation.ask.AskNavigation
import dev.bballmaps.presentation.ask.AskNote
import dev.bballmaps.presentation.ask.AskSheet
import dev.bballmaps.presentation.ask.AskViewModel
import dev.bballmaps.presentation.ask.suggestionsFor
import dev.bballmaps.presentation.auth.LinkAccountScreen
import dev.bballmaps.presentation.auth.LinkStatusScreen
import dev.bballmaps.presentation.auth.SessionViewModel
import dev.bballmaps.presentation.auth.SignInScreen
import dev.bballmaps.presentation.coach.AssignmentsArgs
import dev.bballmaps.presentation.coach.AssignmentsScreen
import dev.bballmaps.presentation.coach.CoachHomeScreen
import dev.bballmaps.presentation.coach.GamePrepScreen
import dev.bballmaps.presentation.coach.PlanMonitorScreen
import dev.bballmaps.presentation.common.ErrorRetry
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.player.PlayerHomeScreen
import dev.bballmaps.presentation.player.PlayerPlanScreen
import dev.bballmaps.presentation.chart.ShotChartScreen
import dev.bballmaps.presentation.common.ChartExit
import dev.bballmaps.presentation.common.LocalChartExit
import dev.bballmaps.presentation.game.GameScreen
import dev.bballmaps.presentation.game.PendingGameAnswer
import dev.bballmaps.presentation.home.HomeScreen
import dev.bballmaps.presentation.splash.LeagueViewModel
import dev.bballmaps.presentation.splash.SplashScreen
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** Android back button / gesture. No-op on iOS, where the screens show their own Back button. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** The whole app: a back stack of screens, with the Ask button over every one but the splash. */
@Composable
fun App() {
    val leagueVm = koinViewModel<LeagueViewModel>()
    val askVm = koinViewModel<AskViewModel>()
    val sessionVm = koinViewModel<SessionViewModel>()
    val league by leagueVm.state.collectAsState()
    val session by sessionVm.state.collectAsState()
    val access = session.access
    val ask by askVm.state.collectAsState()

    val scope = rememberCoroutineScope()
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Splash)) }
    // what the game screen reports about itself (filters, highlights), for follow-up questions
    var gameContext by remember { mutableStateOf<String?>(null) }

    // The chart on screen erases itself before the screen changes (see ChartExit).
    val chartExit = remember { ChartExit() }
    var leaving by remember { mutableStateOf(false) }
    fun leaveThen(change: () -> Unit) {
        if (leaving) return
        leaving = true
        scope.launch {
            try { chartExit.run(change) } finally { leaving = false }
        }
    }
    fun push(s: Screen) = leaveThen { stack = stack + s }
    fun pop() { if (stack.size > 1) leaveThen { stack = stack.dropLast(1) } }
    fun replaceTop(s: Screen) { stack = stack.dropLast(1) + s }

    /** Opens the screen an Ask answer picked. */
    fun navigate(nav: AskNavigation) {
        when (val o = nav.outcome) {
            is AskOutcome.OpenChart -> push(Screen.Chart(o.target, o.filter, o.view, nav.id, o.note))
            is AskOutcome.OpenGame -> {
                val pending = o.gameAnswer?.let { PendingGameAnswer(nav.id, nav.question, it) }
                val note = if (pending == null) o.note else null // the game screen shows its own answer card
                val top = stack.last()
                if (top is Screen.Game && top.gameId == o.gameId) replaceTop(top.copy(pending = pending ?: top.pending, note = note))
                else push(Screen.Game(o.gameId, pending, note))
            }
            is AskOutcome.ShowAnswer -> Unit // stays on the sheet
        }
    }
    LaunchedEffect(askVm) { askVm.navigation.collect { navigate(it) } }

    // Signing in or out, or a link changing, starts over from the right home.
    LaunchedEffect(access?.let { it::class }) {
        if (stack.last() != Screen.Splash) stack = listOf(Screen.Home)
    }
    val teamId = (access as? Access.Coach)?.link?.team?.id ?: (access as? Access.Player)?.link?.team?.id
    val inApp = access is Access.Coach || access is Access.Player

    AppTheme {
        CompositionLocalProvider(LocalChartExit provides chartExit) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                PlatformBackHandler(enabled = stack.size > 1) { pop() }
                Box(Modifier.fillMaxSize()) {
                    when (val screen = stack.last()) {
                        Screen.Splash -> SplashScreen(loading = league.loading || access == null) { stack = listOf(Screen.Home) }
                        Screen.Home -> when (access) {
                            null -> session.error?.let { ErrorRetry(it, sessionVm::refresh) } ?: Loading()
                            Access.SignedOut -> SignInScreen(onSignedIn = sessionVm::set)
                            is Access.NeedsLink -> LinkAccountScreen(
                                email = access.me.email,
                                teams = league.league?.teams.orEmpty(),
                                onRetryTeams = leagueVm::retry,
                                onLinked = sessionVm::refresh,
                                onSignOut = sessionVm::signOut,
                            )
                            is Access.Waiting -> LinkStatusScreen(access.link, rejected = false, onRefresh = sessionVm::refresh,
                                onStartOver = sessionVm::startOver, onSignOut = sessionVm::signOut)
                            is Access.Rejected -> LinkStatusScreen(access.link, rejected = true, onRefresh = sessionVm::refresh,
                                onStartOver = sessionVm::startOver, onSignOut = sessionVm::signOut)
                            is Access.Coach -> CoachHomeScreen(
                                link = access.link,
                                onOpenGame = { push(Screen.GamePrep(it)) },
                                onExplore = { push(Screen.Explore) },
                                onSignOut = sessionVm::signOut,
                            )
                            is Access.Player -> PlayerHomeScreen(
                                link = access.link,
                                season = league.season,
                                onScout = { push(Screen.Chart(it.toChartTarget())) },
                                onOpenPlan = { push(Screen.PlayerPlan(it)) },
                                onExplore = { push(Screen.Explore) },
                                onSignOut = sessionVm::signOut,
                            )
                        }
                        is Screen.GamePrep -> GamePrepScreen(
                            gameId = screen.gameId,
                            teamId = teamId.orEmpty(),
                            onBack = ::pop,
                            onScout = { push(Screen.Chart(it.toChartTarget())) },
                            onAssign = { push(Screen.Assignments(screen.gameId, it.id, it.shortName)) },
                            onMonitor = { push(Screen.Monitor(screen.gameId)) },
                        )
                        is Screen.Assignments -> AssignmentsScreen(
                            args = AssignmentsArgs(screen.gameId, teamId.orEmpty(), screen.opponentId),
                            opponentName = screen.opponentName,
                            onBack = ::pop,
                            onSubmitted = { replaceTop(Screen.Monitor(screen.gameId)) },
                        )
                        is Screen.Monitor -> PlanMonitorScreen(screen.gameId, onBack = ::pop)
                        is Screen.PlayerPlan -> PlayerPlanScreen(
                            gameId = screen.gameId,
                            onBack = ::pop,
                            onScoutTeam = { push(Screen.Chart(it.toChartTarget())) },
                            onScoutPlayer = { push(Screen.Chart(it.toChartTarget())) },
                        )
                        Screen.Explore -> HomeScreen(
                            league = league.league,
                            error = league.error,
                            onRetry = {
                                leagueVm.retry()
                                stack = listOf(Screen.Splash)
                            },
                            onOpen = { push(Screen.Chart(it)) },
                        )
                        is Screen.Chart -> ShotChartScreen(
                            target = screen.target,
                            season = league.season,
                            onBack = ::pop,
                            onOpenGame = { push(Screen.Game(it)) },
                            initialFilter = screen.filter,
                            initialView = screen.view,
                            askId = screen.askId,
                        )
                        is Screen.Game -> GameScreen(
                            gameId = screen.gameId,
                            pending = screen.pending,
                            onBack = ::pop,
                            onContext = { gameContext = it },
                        )
                    }

                    val top = stack.last()
                    // not on the assignments board, where it would cover Submit
                    if (top != Screen.Splash && top !is Screen.Assignments && (top != Screen.Home || inApp)) {
                        Column(
                            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
                            horizontalAlignment = Alignment.End,
                        ) {
                            top.note?.let { note ->
                                AskNote(note, onDismiss = { replaceTop(top.withoutNote()) }, modifier = Modifier.padding(bottom = 10.dp))
                            }
                            ExtendedFloatingActionButton(
                                onClick = askVm::open,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) { Text("✦ Ask") }
                        }
                    }
                }
                if (ask.open) {
                    AskSheet(
                        state = ask.sheet,
                        suggestions = suggestionsFor(stack.last().askFrom),
                        onAsk = { question ->
                            val top = stack.last()
                            askVm.ask(question, top.askContext(gameContext), (top as? Screen.Game)?.gameId)
                        },
                        onDismiss = askVm::dismiss,
                    )
                }
            }
        }
    }
}
