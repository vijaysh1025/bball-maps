package dev.bballmaps.api

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.expediagroup.graphql.generator.scalars.ID
import dev.bballmaps.domain.ShotZone

enum class Conference { EAST, WEST }

enum class SeasonType(@GraphQLIgnore val code: Int) {
    PRESEASON(1), REGULAR(2), POSTSEASON(3), PLAY_IN(5);

    companion object {
        fun of(code: Int) = entries.firstOrNull { it.code == code } ?: REGULAR
    }
}

enum class HomeAway { HOME, AWAY }

data class Team(
    val id: ID,
    val abbreviation: String,
    val displayName: String,
    val shortName: String,
    val location: String,
    @GraphQLDescription("Hex colour without #, from ESPN")
    val color: String?,
    val altColor: String?,
    val logoUrl: String?,
    val conference: Conference?,
) {
    fun roster(): List<Player> = Repo.playersByTeam(id.value)
}

data class Player(
    val id: ID,
    val fullName: String,
    val position: String?,
    val jersey: String?,
    val headshotUrl: String?,
    @GraphQLIgnore val teamId: String?,
) {
    fun team(): Team? = teamId?.let { Repo.team(it) }
}

data class SearchResults(val teams: List<Team>, val players: List<Player>)

data class PlayerVolume(val player: Player, val attempts: Int, val fgPct: Double)

@GraphQLDescription("Which shots to show. Pick a player or a team (or neither for the whole league).")
data class ShotFilter(
    val season: Int,
    val seasonType: SeasonType? = null,
    val playerId: ID? = null,
    val teamId: ID? = null,
    val opponentId: ID? = null,
    val periods: List<Int>? = null,
    val lastNGames: Int? = null,
    val homeAway: HomeAway? = null,
    val made: Boolean? = null,
    val zones: List<ShotZone>? = null,
    @GraphQLDescription("Only these games, e.g. an opponent's last few")
    val gameIds: List<ID>? = null,
    @GraphQLDescription("true: only assisted shots; false: only unassisted")
    val assisted: Boolean? = null,
    @GraphQLDescription("Only shots this player assisted")
    val assisterId: ID? = null,
)

data class Shot(
    val id: ID,
    val gameId: ID,
    val gameDate: String,
    val opponent: String,
    val period: Int,
    val clock: String,
    @GraphQLDescription("Court feet across, 0..50")
    val x: Double,
    @GraphQLDescription("Court feet from the baseline")
    val y: Double,
    val distanceFt: Int?,
    val made: Boolean,
    val pointsAttempted: Int,
    val points: Int,
    val shotType: String,
    val zone: ShotZone,
    val shooterId: ID,
    val shooterName: String,
    @GraphQLDescription("Who assisted a made shot, if anyone")
    val assisterId: ID? = null,
    val assisterName: String? = null,
)

data class ZoneSplit(val zone: ShotZone, val attempts: Int, val makes: Int, val fgPct: Double)

data class ShotTotals(
    val attempts: Int,
    val makes: Int,
    val fgPct: Double,
    val threeAttempts: Int,
    val threeMakes: Int,
    val fg3Pct: Double,
    val efgPct: Double,
    val points: Int,
)

data class ShotChart(
    val shots: List<Shot>,
    val zones: List<ZoneSplit>,
    val totals: ShotTotals,
    val leagueBaseline: List<ZoneSplit>,
    val games: Int,
)

@GraphQLDescription("A game, finished or upcoming. `plays` is the full play-by-play in order.")
data class Game(
    val id: ID,
    @GraphQLDescription("US Eastern date the game was played, yyyy-mm-dd")
    val date: String,
    val season: Int,
    val seasonType: SeasonType,
    val homeScore: Int?,
    val awayScore: Int?,
    @GraphQLIgnore val homeTeamId: String,
    @GraphQLIgnore val awayTeamId: String,
    @GraphQLDescription("Tip-off, ISO-8601 with offset")
    val startTime: String = "",
    @GraphQLDescription("ESPN status, e.g. STATUS_SCHEDULED or STATUS_FINAL")
    val status: String = "",
) {
    val isFinal: Boolean get() = status == "STATUS_FINAL"

    fun homeTeam(): Team? = Repo.team(homeTeamId)
    fun awayTeam(): Team? = Repo.team(awayTeamId)

    @GraphQLDescription("Every play in order. Empty for games ingested before plays were stored: run `ingest reprocess`.")
    fun plays(): List<Play> = Repo.plays(id.value)
}

data class Play(
    val id: ID,
    @GraphQLDescription("Order within the game; increases with every play")
    val sequence: Int,
    val period: Int,
    val clock: String,
    val teamId: ID?,
    @GraphQLDescription("First participant: the shooter, rebounder, fouler and so on")
    val athleteId: ID?,
    val athleteName: String?,
    val type: String,
    val text: String,
    val scoringPlay: Boolean,
    val scoreValue: Int,
    val shootingPlay: Boolean,
    @GraphQLDescription("1 for a free throw, 2 or 3 for a field goal, 0 otherwise")
    val pointsAttempted: Int,
    val homeScore: Int,
    val awayScore: Int,
    @GraphQLDescription("Location of a field-goal attempt; null for every other play")
    val shot: Shot?,
)
