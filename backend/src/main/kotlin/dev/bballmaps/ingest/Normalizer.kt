package dev.bballmaps.ingest

import dev.bballmaps.Config
import dev.bballmaps.domain.Court
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate
import java.time.OffsetDateTime

// --- tolerant JSON access: ESPN payloads are undocumented, so every field is optional ---

fun JsonElement?.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
fun JsonElement?.arr(key: String): JsonArray = ((this as? JsonObject)?.get(key) as? JsonArray) ?: JsonArray(emptyList())
fun JsonElement?.str(key: String): String? =
    ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
fun JsonElement?.int(key: String): Int? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.let { it.intOrNull ?: it.content.toIntOrNull() }
fun JsonElement?.dbl(key: String): Double? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.doubleOrNull
fun JsonElement?.bool(key: String): Boolean? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.booleanOrNull

data class TeamRow(
    val id: String, val abbreviation: String, val displayName: String, val shortName: String,
    val location: String, val color: String?, val altColor: String?, val logoUrl: String?,
)

data class PlayerRow(
    val id: String, val fullName: String, val position: String?, val jersey: String?,
    val headshotUrl: String?, val teamId: String?,
)

data class CoachRow(val id: String, val fullName: String, val teamId: String)

data class GameRow(
    val id: String, val startTime: OffsetDateTime, val gameDate: LocalDate, val season: Int, val seasonType: Int,
    val status: String, val homeTeamId: String, val awayTeamId: String, val homeScore: Int?, val awayScore: Int?,
)

data class ShotRow(
    val id: String, val gameId: String, val season: Int, val seasonType: Int, val gameDate: LocalDate,
    val teamId: String, val opponentId: String, val isHome: Boolean, val shooterId: String, val assisterId: String?,
    val period: Int, val clock: String, val x: Double, val y: Double, val distanceFt: Int?, val made: Boolean,
    val pointsAttempted: Int, val points: Int, val shotType: String, val zone: String,
)

data class PlayRow(
    val id: String, val gameId: String, val seq: Int, val period: Int, val clock: String, val teamId: String?,
    val athleteId: String?, val type: String, val text: String, val scoringPlay: Boolean, val scoreValue: Int,
    val shootingPlay: Boolean, val pointsAttempted: Int, val homeScore: Int, val awayScore: Int,
)

/** One player's line in a game's box score. [minutes] is null when ESPN doesn't give it. */
data class AppearanceRow(val gameId: String, val playerId: String, val teamId: String, val starter: Boolean, val minutes: Int?)

data class GameDetail(
    val game: GameRow,
    val players: List<PlayerRow>,
    val shots: List<ShotRow>,
    val plays: List<PlayRow> = emptyList(),
    val appearances: List<AppearanceRow> = emptyList(),
)

object Normalizer {
    private val distanceRe = Regex("""(\d+)-foot""")

    fun teams(teamsJson: JsonObject): List<TeamRow> =
        teamsJson.arr("sports").firstOrNull().arr("leagues").firstOrNull().arr("teams").mapNotNull { wrapper ->
            val t = wrapper.obj("team") ?: return@mapNotNull null
            TeamRow(
                id = t.str("id") ?: return@mapNotNull null,
                abbreviation = t.str("abbreviation") ?: "",
                displayName = t.str("displayName") ?: "",
                shortName = t.str("shortDisplayName") ?: t.str("name") ?: "",
                location = t.str("location") ?: "",
                color = t.str("color"),
                altColor = t.str("alternateColor"),
                logoUrl = t.arr("logos").firstOrNull().str("href"),
            )
        }

    /** team id -> "EAST" / "WEST" */
    fun conferences(standings: JsonObject): Map<String, String> = buildMap {
        for (child in standings.arr("children")) {
            val name = child.str("name") ?: continue
            val conf = when {
                name.startsWith("East", ignoreCase = true) -> "EAST"
                name.startsWith("West", ignoreCase = true) -> "WEST"
                else -> continue
            }
            for (entry in child.obj("standings").arr("entries")) entry.obj("team").str("id")?.let { put(it, conf) }
        }
    }

    fun roster(rosterJson: JsonObject, teamId: String): List<PlayerRow> =
        rosterJson.arr("athletes").mapNotNull { a ->
            PlayerRow(
                id = a.str("id") ?: return@mapNotNull null,
                fullName = a.str("fullName") ?: a.str("displayName") ?: return@mapNotNull null,
                position = a.obj("position").str("abbreviation"),
                jersey = a.str("jersey"),
                headshotUrl = a.obj("headshot").str("href"),
                teamId = teamId,
            )
        }

    /** ESPN's roster payload lists the head coach under "coach". */
    fun coaches(rosterJson: JsonObject, teamId: String): List<CoachRow> =
        rosterJson.arr("coach").mapNotNull { c ->
            val name = listOfNotNull(c.str("firstName"), c.str("lastName")).joinToString(" ").trim()
            CoachRow(id = c.str("id") ?: return@mapNotNull null, fullName = name.ifEmpty { return@mapNotNull null }, teamId = teamId)
        }

    fun scoreboardGames(scoreboard: JsonObject): List<GameRow> =
        scoreboard.arr("events").mapNotNull { e -> gameFrom(e, e.obj("competitions") ?: e.arr("competitions").firstOrNull()) }

    private fun gameFrom(event: JsonElement, competition: JsonElement?): GameRow? {
        val id = event.str("id") ?: return null
        val start = (competition.str("date") ?: event.str("date"))?.let { parseEspnTime(it) } ?: return null
        val competitors = competition.arr("competitors")
        val home = competitors.firstOrNull { it.str("homeAway") == "home" } ?: return null
        val away = competitors.firstOrNull { it.str("homeAway") == "away" } ?: return null
        val season = event.obj("season")
        val status = event.obj("status").obj("type").str("name")
            ?: competition.obj("status").obj("type").str("name") ?: "UNKNOWN"
        return GameRow(
            id = id,
            startTime = start,
            gameDate = start.atZoneSameInstant(Config.eastern).toLocalDate(),
            season = season.int("year") ?: Config.currentSeason(),
            seasonType = season.int("type") ?: 2,
            status = status,
            homeTeamId = home.str("id") ?: home.obj("team").str("id") ?: return null,
            awayTeamId = away.str("id") ?: away.obj("team").str("id") ?: return null,
            homeScore = home.int("score"),
            awayScore = away.int("score"),
        )
    }

    /** ESPN times look like 2026-12-09T00:00Z (no seconds). */
    fun parseEspnTime(s: String): OffsetDateTime? = runCatching {
        OffsetDateTime.parse(if (Regex("""T\d\d:\d\dZ$""").containsMatchIn(s)) s.replace("Z", ":00Z") else s)
    }.getOrNull()

    fun summary(eventId: String, summary: JsonObject): GameDetail? {
        val header = summary.obj("header")
        val competition = header.arr("competitions").firstOrNull()
        val game = gameFrom(
            JsonObject(mapOf(
                "id" to JsonPrimitive(eventId),
                "season" to (header.obj("season") ?: JsonObject(emptyMap())),
                "status" to (competition.obj("status") ?: JsonObject(emptyMap())),
            )),
            competition,
        ) ?: return null

        val players = summary.obj("boxscore").arr("players").flatMap { teamBlock ->
            val teamId = teamBlock.obj("team").str("id")
            teamBlock.arr("statistics").flatMap { it.arr("athletes") }.mapNotNull { a ->
                val ath = a.obj("athlete") ?: return@mapNotNull null
                PlayerRow(
                    id = ath.str("id") ?: return@mapNotNull null,
                    fullName = ath.str("displayName") ?: return@mapNotNull null,
                    position = ath.obj("position").str("abbreviation"),
                    jersey = ath.str("jersey"),
                    headshotUrl = ath.obj("headshot").str("href"),
                    teamId = teamId,
                )
            }
        }.distinctBy { it.id }

        val appearances = summary.obj("boxscore").arr("players").flatMap { teamBlock ->
            val teamId = teamBlock.obj("team").str("id") ?: return@flatMap emptyList()
            teamBlock.arr("statistics").flatMap { group ->
                // the minutes column: by key ("minutes") or by label ("MIN")
                val keys = group.arr("keys").map { (it as? JsonPrimitive)?.content }
                val labels = group.arr("labels").map { (it as? JsonPrimitive)?.content }
                val minIdx = keys.indexOf("minutes").takeIf { it >= 0 } ?: labels.indexOf("MIN")
                group.arr("athletes").mapNotNull { a ->
                    val id = a.obj("athlete").str("id") ?: return@mapNotNull null
                    if (a.bool("didNotPlay") == true) return@mapNotNull null
                    val stats = a.arr("stats")
                    val minutes = if (minIdx >= 0) (stats.getOrNull(minIdx) as? JsonPrimitive)?.content?.substringBefore(':')?.toIntOrNull() else null
                    AppearanceRow(game.id, id, teamId, starter = a.bool("starter") == true, minutes = minutes)
                }
            }
        }.distinctBy { it.playerId }

        val rawPlays = summary.arr("plays")
        val shots = rawPlays.mapNotNull { p -> shot(p, game) }
        var last = 0
        val plays = rawPlays.mapNotNull { p -> play(p, game.id, last + 1)?.also { last = it.seq } }
        return GameDetail(game, players, shots, plays, appearances)
    }

    /** One play-by-play row. `nextSeq` stands in when ESPN leaves out sequenceNumber. */
    fun play(p: JsonElement, gameId: String, nextSeq: Int): PlayRow? {
        val id = p.str("id") ?: return null
        return PlayRow(
            id = id,
            gameId = gameId,
            seq = p.int("sequenceNumber") ?: nextSeq,
            period = p.obj("period").int("number") ?: 0,
            clock = p.obj("clock").str("displayValue") ?: "",
            teamId = p.obj("team").str("id"),
            athleteId = p.arr("participants").firstOrNull().obj("athlete").str("id"),
            // ESPN puts a line break in some types, e.g. "Bad Pass\nTurnover"
            type = (p.obj("type").str("text") ?: "Play").replace('\n', ' '),
            text = p.str("text") ?: "",
            scoringPlay = p.bool("scoringPlay") == true,
            scoreValue = p.int("scoreValue") ?: 0,
            shootingPlay = p.bool("shootingPlay") == true,
            pointsAttempted = p.int("pointsAttempted") ?: 0,
            homeScore = p.int("homeScore") ?: 0,
            awayScore = p.int("awayScore") ?: 0,
        )
    }

    fun shot(p: JsonElement, game: GameRow): ShotRow? {
        if (p.bool("shootingPlay") != true) return null
        val attempted = p.int("pointsAttempted") ?: return null
        if (attempted !in 2..3) return null // free throws carry no location
        val coord = p.obj("coordinate") ?: return null
        val ex = coord.dbl("x") ?: return null
        val ey = coord.dbl("y") ?: return null
        if (!Court.isValidEspn(ex, ey)) return null
        val (x, y) = Court.fromEspn(ex, ey)

        val teamId = p.obj("team").str("id") ?: return null
        val participants = p.arr("participants").mapNotNull { it.obj("athlete").str("id") }
        val shooter = participants.firstOrNull() ?: return null
        val made = p.bool("scoringPlay") == true
        val text = p.str("text") ?: ""
        val isHome = teamId == game.homeTeamId
        return ShotRow(
            id = p.str("id") ?: return null,
            gameId = game.id,
            season = game.season,
            seasonType = game.seasonType,
            gameDate = game.gameDate,
            teamId = teamId,
            opponentId = if (isHome) game.awayTeamId else game.homeTeamId,
            isHome = isHome,
            shooterId = shooter,
            // on a make the second participant is the assister; on a miss it is usually the blocker
            assisterId = if (made) participants.getOrNull(1) else null,
            period = p.obj("period").int("number") ?: 0,
            clock = p.obj("clock").str("displayValue") ?: "",
            x = x,
            y = y,
            distanceFt = distanceRe.find(text)?.groupValues?.get(1)?.toIntOrNull(),
            made = made,
            pointsAttempted = attempted,
            points = if (made) (p.int("scoreValue") ?: attempted) else 0,
            shotType = p.obj("type").str("text") ?: "Shot",
            zone = Court.zone(x, y, attempted).name,
        )
    }
}
