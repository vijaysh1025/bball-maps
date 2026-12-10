package dev.bballmaps.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.data.ChartTarget
import dev.bballmaps.app.graphql.TeamsQuery
import dev.bballmaps.app.ui.AppTheme
import dev.bballmaps.app.ui.GameScreen
import dev.bballmaps.app.ui.HomeScreen
import dev.bballmaps.app.ui.ShotChartScreen
import dev.bballmaps.app.ui.SplashScreen

private sealed interface Screen {
    data object Splash : Screen
    data object Home : Screen
    data class Chart(val target: ChartTarget) : Screen
    data class Game(val gameId: String) : Screen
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
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Splash)) }
    var teams by remember { mutableStateOf<TeamsQuery.Data?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    fun push(s: Screen) { stack = stack + s }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }

    AppTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            PlatformBackHandler(enabled = stack.size > 1) { pop() }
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
                )
                is Screen.Game -> GameScreen(api = api, gameId = screen.gameId, onBack = ::pop)
            }
        }
    }
}
