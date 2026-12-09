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
