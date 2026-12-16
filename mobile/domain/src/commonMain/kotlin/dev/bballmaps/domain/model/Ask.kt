package dev.bballmaps.domain.model

/** Which screen the server says answers a question. */
enum class AskScreen { HOME, TEAM, PLAYER, GAME }

/** Filters and highlights for the game screen, from a question about one game. */
data class GameAnswer(
    val answer: String,
    val team: HomeAway?,
    val playerId: String?,
    val made: Boolean?,
    val periods: List<Int>,
    val pointsAttempted: Int?,
    val zones: List<ShotZone>,
    val highlightPlayIds: List<String>,
    val focusPlayId: String?,
) {
    val filter: PlayFilter
        get() = PlayFilter(team = team, playerId = playerId, made = made, periods = periods, pointsAttempted = pointsAttempted, zones = zones)
}

/** The server's reply to a question, as it sent it. [AskOutcome] is what the app does with it. */
data class AskReply(
    val answer: String,
    val screen: AskScreen,
    val team: Team?,
    val player: Player?,
    val gameId: String?,
    val chartFilter: ChartFilter,
    val view: ChartView,
    val gameAnswer: GameAnswer?,
)

/** What to do with an answer: open a chart, open a game, or just show the words. */
sealed interface AskOutcome {
    data class OpenChart(val target: ChartTarget, val filter: ChartFilter, val view: ChartView, val note: String) : AskOutcome

    /** [gameAnswer] null means the game opens as it is, with [note] shown over it. */
    data class OpenGame(val gameId: String, val gameAnswer: GameAnswer?, val note: String) : AskOutcome

    data class ShowAnswer(val answer: String) : AskOutcome
}
