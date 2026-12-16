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
import dev.bballmaps.domain.model.AskOutcome
import dev.bballmaps.presentation.ask.AskNavigation
import dev.bballmaps.presentation.ask.AskNote
import dev.bballmaps.presentation.ask.AskSheet
import dev.bballmaps.presentation.ask.AskViewModel
import dev.bballmaps.presentation.ask.suggestionsFor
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
    val league by leagueVm.state.collectAsState()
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

    AppTheme {
        CompositionLocalProvider(LocalChartExit provides chartExit) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                PlatformBackHandler(enabled = stack.size > 1) { pop() }
                Box(Modifier.fillMaxSize()) {
                    when (val screen = stack.last()) {
                        Screen.Splash -> SplashScreen(loading = league.loading) { stack = listOf(Screen.Home) }
                        Screen.Home -> HomeScreen(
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
                    if (top != Screen.Splash) {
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
