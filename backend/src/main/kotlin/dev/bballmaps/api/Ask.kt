package dev.bballmaps.api

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.expediagroup.graphql.generator.scalars.ID
import com.github.benmanes.caffeine.cache.Caffeine
import dev.bballmaps.Config
import dev.bballmaps.auth.UserError
import dev.bballmaps.db.Db
import dev.bballmaps.db.query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.time.Duration

enum class AskScreen { HOME, TEAM, PLAYER, GAME }

enum class ChartViewKind { DOTS, ZONES }

@GraphQLDescription("Where the app should go for a plain-English question, and what to show there")
data class AskResult(
    val answer: String,
    val screen: AskScreen,
    @GraphQLIgnore val teamId: String?,
    @GraphQLIgnore val playerId: String?,
    val gameId: ID?,
    @GraphQLDescription("Team or player chart filter: makes (true), misses (false) or all (null)")
    val made: Boolean?,
    @GraphQLDescription("Team or player chart: one quarter, 5 for any overtime")
    val period: Int?,
    val lastNGames: Int?,
    val view: ChartViewKind?,
    @GraphQLDescription("For GAME: filters and highlights inside the game screen")
    val gameAnswer: GameAnswer?,
) {
    fun team(): Team? = teamId?.let { Repo.team(it) }
    fun player(): Player? = playerId?.let { Repo.player(it) }
}

/**
 * The app-wide "Ask the chart". A first call routes the question to a screen using a directory
 * of every team, player and game this season. When the question is about what happened inside
 * one game, a second call ([AskGame]) reads that game's play-by-play for filters and highlights.
 */
object Ask {
    private val directories = Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(30)).build<Int, String>()

    suspend fun ask(question: String, context: String?, currentGameId: String?): AskResult = withContext(Dispatchers.IO) {
        val q = question.trim().take(500)
        if (q.isEmpty()) throw UserError("Ask a question")
        val season = Config.currentSeason()
        val directory = directories.get(season) { directory(season) }
        val text = AskGame.structuredAnswer(
            system = SYSTEM,
            data = directory,
            prompt = buildString {
                append("The user is on: ${context?.take(500)?.ifBlank { null } ?: "the home screen"}\n")
                currentGameId?.let { append("Current game id: $it\n") }
                append("Question: $q")
            },
            schema = schema,
        )
        val route = parse(text)
        if (route.screen != AskScreen.GAME || route.gameId == null || !route.analyzeGame) return@withContext route.result
        // Same game as on screen: pass the screen's state along so follow-ups build on it.
        val gameCtx = if (route.gameId == currentGameId) context else null
        val gameAnswer = AskGame.askBlocking(route.gameId, q, gameCtx)
        route.result.copy(answer = gameAnswer.answer.ifBlank { route.result.answer }, gameAnswer = gameAnswer)
    }

    data class Route(val result: AskResult, val gameId: String?, val screen: AskScreen, val analyzeGame: Boolean)

    /** Reads the router's reply, keeping only ids that exist. */
    fun parse(text: String, exists: (kind: String, id: String) -> Boolean = ::exists): Route {
        val o = Json.parseToJsonElement(text).jsonObject
        fun str(k: String) = (o[k] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.takeIf { it.isNotBlank() }
        val teamId = str("teamId")?.takeIf { exists("team", it) }
        val playerId = str("playerId")?.takeIf { exists("player", it) }
        val gameId = str("gameId")?.takeIf { exists("game", it) }
        var screen = str("screen")?.let { s -> AskScreen.entries.firstOrNull { it.name == s } } ?: AskScreen.HOME
        // fall back to home when the id the screen needs is missing
        screen = when (screen) {
            AskScreen.TEAM -> if (teamId != null) screen else AskScreen.HOME
            AskScreen.PLAYER -> if (playerId != null) screen else AskScreen.HOME
            AskScreen.GAME -> if (gameId != null) screen else AskScreen.HOME
            AskScreen.HOME -> screen
        }
        val result = AskResult(
            answer = str("answer") ?: "",
            screen = screen,
            teamId = teamId,
            playerId = playerId,
            gameId = gameId?.let(::ID),
            made = (o["made"] as? JsonPrimitive)?.booleanOrNull,
            period = (o["period"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..5 },
            lastNGames = (o["lastNGames"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..82 },
            view = str("view")?.let { v -> ChartViewKind.entries.firstOrNull { it.name == v } },
            gameAnswer = null,
        )
        return Route(result, gameId, screen, (o["analyzeGame"] as? JsonPrimitive)?.booleanOrNull == true)
    }

    private fun exists(kind: String, id: String): Boolean = when (kind) {
        "team" -> Repo.team(id) != null
        "player" -> Repo.player(id) != null
        else -> Repo.game(id) != null
    }

    /** Every team, player and ingested game this season, one short line each. */
    fun directory(season: Int): String {
        val teams = Repo.teams()
        val abbr = teams.associate { it.id.value to it.abbreviation }
        val players = Db.use { c ->
            c.query("select id, full_name, team_id, position from players where team_id is not null order by team_id, full_name") {
                "${it.getString("id")}: ${it.getString("full_name")} (${abbr[it.getString("team_id")] ?: "?"}${it.getString("position")?.let { p -> ", $p" } ?: ""})"
            }
        }
        val games = Db.use { c ->
            c.query(
                """
                select id, game_date, home_team_id, away_team_id, home_score, away_score from games
                where season = ? and ingested_at is not null order by start_time desc
                """.trimIndent(),
                listOf(season),
            ) {
                "${it.getString("id")}: ${it.getDate("game_date")} ${abbr[it.getString("away_team_id")]} ${it.getInt("away_score")} " +
                    "@ ${abbr[it.getString("home_team_id")]} ${it.getInt("home_score")}"
            }
        }
        return buildString {
            append("Season ${season - 1}-${season % 100}. Today is ${java.time.LocalDate.now(Config.eastern)}.\n\n")
            append("Teams (id: abbreviation name):\n")
            teams.forEach { append("${it.id.value}: ${it.abbreviation} ${it.displayName}\n") }
            append("\nPlayers on current rosters (id: name (team, position)):\n")
            players.forEach { append(it).append('\n') }
            append("\nGames with play-by-play, newest first (id: date AWAY score @ HOME score):\n")
            games.forEach { append(it).append('\n') }
        }
    }

    private val SYSTEM = """
        You are the navigator of a basketball scouting app. Screens:
        - HOME: search and lists of teams and players.
        - TEAM: a team's season shot chart. Filters: made (makes/misses), one period (1-4, 5 = any OT),
          lastNGames (5 or 10 are typical), view DOTS (every shot) or ZONES (FG% by zone vs league).
        - PLAYER: the same chart for one player.
        - GAME: one game's play-by-play with an animated shot chart, which can filter and highlight
          plays inside that game.

        Pick the screen that best answers the user's question and fill in its ids and filters. Use only
        ids from the directory; never invent one. "Last night", "their last game" and dates refer to the
        games list. "This game", "this team" and "him" refer to what the user is looking at now.
        Questions about a moment, a run, a quarter or a player's night in a specific game go to GAME with
        analyzeGame true; just opening a game ("show me the Celtics' last game") is analyzeGame false.
        Questions about tendencies, hot zones or a season go to TEAM or PLAYER, usually view ZONES for
        "where" and "efficiency" questions. answer: one or two plain sentences saying what you are showing.
        Do not state statistics: the screen will show them. If nothing fits, use HOME: the app then stays
        where the user is and shows only your answer, so say what you could not find or what they can ask,
        without claiming to open anything.
    """.trimIndent()

    private val schema by lazy {
        AskGame.objectSchema(
            mapOf(
                "answer" to mapOf("type" to "string"),
                "screen" to mapOf("type" to "string", "enum" to AskScreen.entries.map { it.name }),
                "teamId" to AskGame.nullable("string"),
                "playerId" to AskGame.nullable("string"),
                "gameId" to AskGame.nullable("string"),
                "analyzeGame" to mapOf("type" to "boolean"),
                "made" to AskGame.nullable("boolean"),
                "period" to AskGame.nullable("integer"),
                "lastNGames" to AskGame.nullable("integer"),
                "view" to AskGame.nullable("string", mapOf("enum" to ChartViewKind.entries.map { it.name })),
            ),
        )
    }
}
