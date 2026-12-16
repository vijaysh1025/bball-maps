package dev.bballmaps.app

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.data.ChartTarget
import dev.bballmaps.app.graphql.AskQuery
import dev.bballmaps.app.graphql.TeamsQuery
import dev.bballmaps.app.graphql.type.AskScreen
import dev.bballmaps.app.graphql.type.ChartViewKind
import dev.bballmaps.app.ui.AppTheme
import dev.bballmaps.app.ui.AskNote
import dev.bballmaps.app.ui.AskSheet
import dev.bballmaps.app.ui.AskSheetState
import dev.bballmaps.app.ui.ChartExit
import dev.bballmaps.app.ui.LocalChartExit
import dev.bballmaps.app.ui.ChartFilter
import dev.bballmaps.app.ui.ChartView
import dev.bballmaps.app.ui.GameScreen
import dev.bballmaps.app.ui.HomeScreen
import dev.bballmaps.app.ui.PendingGameAnswer
import dev.bballmaps.app.ui.ShotChartScreen
import dev.bballmaps.app.ui.SplashScreen
import dev.bballmaps.app.ui.asTarget
import dev.bballmaps.app.ui.suggestionsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface Screen {
    /** The answer to show on this screen when Ask opened it; cleared once dismissed. */
    val note: String? get() = null

    data object Splash : Screen
    data object Home : Screen
    data class Chart(
        val target: ChartTarget,
        val filter: ChartFilter = ChartFilter(),
        val view: ChartView = ChartView.DOTS,
        val askId: Int = 0,
        override val note: String? = null,
    ) : Screen
    data class Game(
        val gameId: String,
        val pending: PendingGameAnswer? = null,
        override val note: String? = null,
    ) : Screen
}

/** Android back button / gesture. No-op on iOS, where the screens show their own Back button. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

@Composable
fun App() {
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory()) }
            .crossfade(true)
            .build()
    }
    val api = remember { Api() }
    val scope = rememberCoroutineScope()
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Splash)) }
    var teams by remember { mutableStateOf<TeamsQuery.Data?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var askOpen by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(AskSheetState()) }
    var askCount by remember { mutableStateOf(0) }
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

    /** Opens the screen the answer picked. Returns false when the answer stays on the sheet. */
    fun navigate(question: String, r: AskQuery.Ask): Boolean {
        val id = ++askCount
        val filter = ChartFilter(made = r.made, period = r.period, lastNGames = r.lastNGames)
        val view = if (r.view == ChartViewKind.ZONES) ChartView.ZONES else ChartView.DOTS
        val top = stack.last()
        when (r.screen) {
            AskScreen.TEAM -> r.team?.teamFields?.let { push(Screen.Chart(it.asTarget(), filter, view, id, r.answer)) } ?: return false
            AskScreen.PLAYER -> r.player?.playerFields?.let { push(Screen.Chart(it.asTarget(), filter, view, id, r.answer)) } ?: return false
            AskScreen.GAME -> {
                val gameId = r.gameId ?: return false
                val pending = r.gameAnswer?.let { PendingGameAnswer(id, question, it.gameAnswerFields) }
                val note = if (pending == null) r.answer else null // the game screen shows its own answer card
                if (top is Screen.Game && top.gameId == gameId) replaceTop(top.copy(pending = pending ?: top.pending, note = note))
                else push(Screen.Game(gameId, pending, note))
            }
            else -> return false
        }
        return true
    }

    fun runAsk(question: String) {
        val top = stack.last()
        val context = when (top) {
            is Screen.Chart -> "${top.target.title} ${if (top.target.kind.name == "TEAM") "team" else "player"} shot chart " +
                "(${top.target.kind.name.lowercase()} id ${top.target.id})"
            is Screen.Game -> gameContext?.takeIf { it.startsWith("Game ${top.gameId}") } ?: "Game ${top.gameId}"
            else -> "the home screen"
        }
        ask = AskSheetState(loading = true, question = question)
        scope.launch {
            try {
                val r = api.ask(question, context, (top as? Screen.Game)?.gameId)
                if (navigate(question, r)) {
                    ask = AskSheetState()
                    askOpen = false
                } else {
                    ask = AskSheetState(question = question, answer = r.answer.ifBlank { "I couldn't find a chart for that." })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ask = AskSheetState(question = question, error = e.message ?: "Couldn't ask right now")
            }
        }
    }

    AppTheme {
        CompositionLocalProvider(LocalChartExit provides chartExit) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            PlatformBackHandler(enabled = stack.size > 1) { pop() }
            Box(Modifier.fillMaxSize()) {
                when (val screen = stack.last()) {
                    Screen.Splash -> SplashScreen(api) { data, error ->
                        teams = data
                        loadError = error
                        stack = listOf(Screen.Home)
                    }
                    Screen.Home -> HomeScreen(
                        api = api,
                        teams = teams,
                        error = loadError,
                        onRetry = { stack = listOf(Screen.Splash) },
                        onOpen = { push(Screen.Chart(it)) },
                    )
                    is Screen.Chart -> ShotChartScreen(
                        api = api,
                        target = screen.target,
                        season = teams?.currentSeason ?: 2027,
                        onBack = ::pop,
                        onOpenGame = { push(Screen.Game(it)) },
                        initialFilter = screen.filter,
                        initialView = screen.view,
                        askId = screen.askId,
                    )
                    is Screen.Game -> GameScreen(
                        api = api,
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
                            AskNote(note, onDismiss = {
                                replaceTop(
                                    when (top) {
                                        is Screen.Chart -> top.copy(note = null)
                                        is Screen.Game -> top.copy(note = null)
                                        else -> top
                                    },
                                )
                            }, modifier = Modifier.padding(bottom = 10.dp))
                        }
                        ExtendedFloatingActionButton(
                            onClick = { askOpen = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Text("✦ Ask") }
                    }
                }
            }
            if (askOpen) {
                AskSheet(
                    state = ask,
                    suggestions = suggestionsFor(
                        when (stack.last()) {
                            is Screen.Game -> "game"
                            is Screen.Chart -> "chart"
                            else -> "home"
                        },
                    ),
                    onAsk = ::runAsk,
                    onDismiss = { askOpen = false },
                )
            }
        }
        }
    }
}
