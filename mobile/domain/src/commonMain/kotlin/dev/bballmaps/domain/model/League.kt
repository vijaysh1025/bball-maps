package dev.bballmaps.domain.model

enum class Conference { EAST, WEST }

data class Team(
    val id: String,
    val abbreviation: String,
    val displayName: String,
    val shortName: String,
    val location: String,
    /** Hex colour without #, from ESPN. */
    val colorHex: String?,
    val logoUrl: String?,
    val conference: Conference?,
)

/** The few team fields a player row needs. */
data class TeamRef(val id: String, val abbreviation: String, val colorHex: String?)

data class Player(
    val id: String,
    val fullName: String,
    val position: String?,
    val jersey: String?,
    val headshotUrl: String?,
    val team: TeamRef?,
)

/** The season on show and every team in it. */
data class League(val currentSeason: Int, val teams: List<Team>)

/** A player and how many shots they took this season. */
data class PlayerVolume(val player: Player, val attempts: Int, val fgPct: Double)

data class SearchResults(val teams: List<Team>, val players: List<Player>) {
    val isEmpty: Boolean get() = teams.isEmpty() && players.isEmpty()
}
