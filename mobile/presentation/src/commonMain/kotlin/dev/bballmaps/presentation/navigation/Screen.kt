package dev.bballmaps.presentation.navigation

import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.ChartView
import dev.bballmaps.domain.model.TargetKind
import dev.bballmaps.presentation.ask.AskFrom
import dev.bballmaps.presentation.game.PendingGameAnswer

/** A screen on the back stack. */
internal sealed interface Screen {
    /** The answer to show on this screen when Ask opened it; cleared once dismissed. */
    val note: String? get() = null

    data object Splash : Screen
    /** The signed-in user's home: sign-in, linking, or the coach's or player's home. */
    data object Home : Screen
    /** Every team and player: the original home screen. */
    data object Explore : Screen
    data class GamePrep(val gameId: String) : Screen
    data class Assignments(val gameId: String, val opponentId: String, val opponentName: String) : Screen
    data class Monitor(val gameId: String) : Screen
    data class PlayerPlan(val gameId: String) : Screen
    data class Chart(
        val target: ChartTarget,
        val filter: ChartFilter = ChartFilter(),
        val view: ChartView = ChartView.DOTS,
        /** Changes when Ask opens this chart, so its filters start fresh. */
        val askId: Int = 0,
        override val note: String? = null,
    ) : Screen
    data class Game(
        val gameId: String,
        val pending: PendingGameAnswer? = null,
        override val note: String? = null,
    ) : Screen
}

internal fun Screen.withoutNote(): Screen = when (this) {
    is Screen.Chart -> copy(note = null)
    is Screen.Game -> copy(note = null)
    else -> this
}

internal val Screen.askFrom: AskFrom
    get() = when (this) {
        is Screen.Game -> AskFrom.GAME
        is Screen.Chart -> AskFrom.CHART
        else -> AskFrom.HOME
    }

/**
 * The screen in words, sent with a question. [gameContext] is what the game screen last said
 * about itself (its filters and highlights), used when it is about the game on show.
 */
internal fun Screen.askContext(gameContext: String?): String = when (this) {
    is Screen.Chart -> {
        val kind = if (target.kind == TargetKind.TEAM) "team" else "player"
        "${target.title} $kind shot chart ($kind id ${target.id})"
    }
    is Screen.Game -> gameContext?.takeIf { it.startsWith("Game $gameId") } ?: "Game $gameId"
    else -> "the home screen"
}
