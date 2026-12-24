package dev.bballmaps.api

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.scalars.ID
import com.github.benmanes.caffeine.cache.Caffeine
import dev.bballmaps.auth.UserError
import dev.bballmaps.domain.ShotZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import org.slf4j.LoggerFactory
import java.time.Duration

@GraphQLDescription(
    "What the game screen should show after a plain-English question. Every filter is the full new value: " +
        "null or an empty list means no filter.",
)
data class GameAnswer(
    @GraphQLDescription("One or two sentences that answer the question")
    val answer: String,
    val team: HomeAway?,
    val playerId: ID?,
    val made: Boolean?,
    val periods: List<Int>,
    @GraphQLDescription("2 or 3 to show only twos or threes")
    val pointsAttempted: Int?,
    val zones: List<ShotZone>,
    @GraphQLDescription("Plays the answer is about; the app rings their shots on the court")
    val highlightPlayIds: List<ID>,
    @GraphQLDescription("The play to scroll the list to, if the answer points at one moment")
    val focusPlayId: ID?,
)

/**
 * "Ask the chart": turns a question about one game into a screen state. The whole
 * play-by-play goes to Claude with a JSON schema for the answer, so the reply is always
 * something the app can apply. The game text is cached, so follow-up questions are cheap.
 */
object AskGame {
    private val log = LoggerFactory.getLogger(AskGame::class.java)
    private const val MODEL = "claude-opus-5-5"

    private val client: AnthropicClient by lazy { AnthropicOkHttpClient.fromEnv() }
    private val transcripts = Caffeine.newBuilder().maximumSize(50).expireAfterAccess(Duration.ofHours(2))
        .build<String, String>()

    suspend fun ask(gameId: String, question: String, current: String?): GameAnswer = withContext(Dispatchers.IO) { askBlocking(gameId, question, current) }

    fun askBlocking(gameId: String, question: String, current: String?): GameAnswer {
        val q = question.trim().take(500)
        if (q.isEmpty()) throw UserError("Ask a question about the game")
        val game = Repo.game(gameId) ?: throw UserError("Unknown game")
        val transcript = transcripts.get(gameId) { transcript(game, Repo.plays(gameId)) }
        if (transcript.isEmpty()) throw UserError("This game has no play-by-play yet")

        val text = structuredAnswer(
            system = SYSTEM,
            data = transcript,
            prompt = buildString {
                current?.takeIf { it.isNotBlank() }?.let { append("The screen currently shows: ${it.take(500)}\n") }
                append("Question: $q")
            },
            schema = schema,
        )
        return parse(text)
    }

    /**
     * One Claude call that must answer in [schema]. [data] is the large, stable part (cached so
     * follow-up questions are cheap); [prompt] is the question.
     */
    fun structuredAnswer(system: String, data: String, prompt: String, schema: BetaJsonOutputFormat.Schema): String {
        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(4096L)
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
            .outputConfig(
                BetaOutputConfig.builder()
                    .effort(BetaOutputConfig.Effort.LOW) // lookups over known data: speed matters more than depth
                    .format(BetaJsonOutputFormat.builder().schema(schema).build())
                    .build(),
            )
            .systemOfBetaTextBlockParams(listOf(BetaTextBlockParam.builder().text(system).build()))
            .addUserMessageOfContentBlockParams(
                listOf(
                    BetaContentBlockParam.ofText(
                        BetaTextBlockParam.builder().text(data)
                            .cacheControl(BetaCacheControlEphemeral.builder().build()).build(),
                    ),
                    BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(prompt).build()),
                ),
            )
            .build()
        val response = try {
            client.beta().messages().create(params)
        } catch (e: AnthropicServiceException) {
            log.warn("ask failed: ${e.statusCode()} ${e.message}")
            throw UserError("Claude couldn't answer right now (${e.statusCode()})")
        } catch (e: AnthropicException) {
            log.warn("ask failed: ${e.message}") // network trouble or no credentials
            throw UserError("Claude couldn't answer right now")
        }
        if (response.stopReason().orElse(null) == BetaStopReason.REFUSAL) {
            throw UserError("Claude declined that question. Try asking it another way.")
        }
        return response.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
    }

    /** JSON-schema building blocks shared by the ask schemas. */
    fun nullable(type: String, extra: Map<String, Any> = emptyMap()) =
        mapOf("anyOf" to listOf(mapOf("type" to type) + extra, mapOf("type" to "null")))

    fun objectSchema(props: Map<String, Any>): BetaJsonOutputFormat.Schema = BetaJsonOutputFormat.Schema.builder()
        .putAdditionalProperty("type", JsonValue.from("object"))
        .putAdditionalProperty("properties", JsonValue.from(props))
        .putAdditionalProperty("required", JsonValue.from(props.keys.toList()))
        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
        .build()

    /** Reads the structured reply. Unknown ids and zones are dropped rather than failing the request. */
    fun parse(text: String): GameAnswer {
        val o = Json.parseToJsonElement(text).jsonObject
        fun str(k: String) = (o[k] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.takeIf { it.isNotBlank() }
        fun list(k: String) = (o[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
        return GameAnswer(
            answer = str("answer") ?: "",
            team = str("team")?.let { t -> HomeAway.entries.firstOrNull { it.name == t } },
            playerId = str("playerId")?.let(::ID),
            made = (o["made"] as? JsonPrimitive)?.booleanOrNull,
            periods = (o["periods"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull }.filter { it in 1..10 },
            pointsAttempted = (o["pointsAttempted"] as? JsonPrimitive)?.intOrNull?.takeIf { it == 2 || it == 3 },
            zones = list("zones").mapNotNull { z -> ShotZone.entries.firstOrNull { it.name == z } },
            highlightPlayIds = list("highlightPlayIds").take(60).map(::ID),
            focusPlayId = str("focusPlayId")?.let(::ID),
        )
    }

    /** One line per play: compact enough that a whole game is ~15k tokens. */
    fun transcript(game: Game, plays: List<Play>): String {
        if (plays.isEmpty()) return ""
        val home = game.homeTeam()
        val away = game.awayTeam()
        val abbr = mapOf(game.homeTeamId to (home?.abbreviation ?: "HOME"), game.awayTeamId to (away?.abbreviation ?: "AWAY"))
        val players = plays.filter { it.athleteId != null && it.teamId != null }
            .distinctBy { it.athleteId!!.value }
            .groupBy { it.teamId!!.value }
        return buildString {
            append("Game ${game.id.value} on ${game.date}: ${away?.displayName} (AWAY, ${abbr[game.awayTeamId]}) ")
            append("${game.awayScore ?: "?"} at ${home?.displayName} (HOME, ${abbr[game.homeTeamId]}) ${game.homeScore ?: "?"}\n\n")
            append("Players (id: name):\n")
            for ((teamId, ps) in players) {
                append("${abbr[teamId] ?: teamId}: ")
                append(ps.joinToString("; ") { "${it.athleteId!!.value}: ${it.athleteName ?: "?"}" })
                append('\n')
            }
            append("\nPlay-by-play, one per line: playId | period clock | team | text | shot zone and feet from hoop | score away-home\n")
            for (p in plays) {
                append(p.id.value).append(" | Q").append(p.period).append(' ').append(p.clock).append(" | ")
                append(p.teamId?.value?.let { abbr[it] } ?: "-").append(" | ").append(p.text)
                p.shot?.let { s -> append(" | ").append(s.zone.name).append(s.distanceFt?.let { " ${it}ft" } ?: "") }
                append(" | ").append(p.awayScore).append('-').append(p.homeScore).append('\n')
            }
        }
    }

    private val SYSTEM = """
        You drive a basketball app's single-game screen. It has a shot chart of the court and a scrolling
        play-by-play list, with filters for team (HOME or AWAY), one player, made or missed shots, periods,
        twos or threes, and shot zones. The user asks a question in plain English; reply with the screen
        state that best shows the answer, plus a short answer in words.

        - Every field is the complete new value. Use null or [] for a filter you are not setting. Keep a
          filter from the current screen only when the question builds on it ("now just the fourth").
        - Use ids exactly as they appear in the game data. Never invent a player or play id.
        - highlightPlayIds: the specific plays the answer is about (for example a run, a player's misses
          in the clutch, or the shots that decided the game). At most 40.
        - focusPlayId: one play to scroll to when the answer points at a moment, else null.
        - made filters field goals and free throws; zones and pointsAttempted only apply to field goals.
        - answer: one or two plain sentences with the numbers that matter. If the data cannot answer the
          question, say so and leave the filters empty.
    """.trimIndent()

    private val schema: BetaJsonOutputFormat.Schema by lazy {
        objectSchema(
            mapOf(
                "answer" to mapOf("type" to "string"),
                "team" to nullable("string", mapOf("enum" to listOf("HOME", "AWAY"))),
                "playerId" to nullable("string"),
                "made" to nullable("boolean"),
                "periods" to mapOf("type" to "array", "items" to mapOf("type" to "integer")),
                "pointsAttempted" to nullable("integer", mapOf("enum" to listOf(2, 3))),
                "zones" to mapOf("type" to "array", "items" to mapOf("type" to "string", "enum" to ShotZone.entries.map { it.name })),
                "highlightPlayIds" to mapOf("type" to "array", "items" to mapOf("type" to "string")),
                "focusPlayId" to nullable("string"),
            ),
        )
    }
}
