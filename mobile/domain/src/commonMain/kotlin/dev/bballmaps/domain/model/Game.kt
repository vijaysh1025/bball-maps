package dev.bballmaps.domain.model

enum class HomeAway { HOME, AWAY }

/** A game without its plays: enough for a list row or a scoreboard. */
data class GameSummary(
    val id: String,
    /** US Eastern date, yyyy-mm-dd. */
    val date: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val homeTeam: Team?,
    val awayTeam: Team?,
) {
    fun teamId(side: HomeAway): String? = if (side == HomeAway.HOME) homeTeam?.id else awayTeam?.id
}

/** Where a field-goal attempt was taken, in court feet. */
data class PlayShot(
    val id: String,
    val x: Double,
    val y: Double,
    val made: Boolean,
    val zone: ShotZone,
    val distanceFt: Int?,
    val pointsAttempted: Int,
)

data class Play(
    val id: String,
    val sequence: Int,
    val period: Int,
    val clock: String,
    val teamId: String?,
    val athleteId: String?,
    val athleteName: String?,
    val type: String,
    val text: String,
    val scoringPlay: Boolean,
    val scoreValue: Int,
    val shootingPlay: Boolean,
    /** 1 for a free throw, 2 or 3 for a field goal, 0 otherwise. */
    val pointsAttempted: Int,
    val homeScore: Int,
    val awayScore: Int,
    val shot: PlayShot?,
)

/** A player who appears in the play-by-play, with the team they played for in this game. */
data class GamePlayer(val id: String, val name: String, val teamId: String)

data class Game(val summary: GameSummary, val plays: List<Play>) {
    val id: String get() = summary.id

    /** Everyone in the play-by-play, by name. */
    val players: List<GamePlayer> by lazy {
        plays
            .mapNotNull { p ->
                if (p.athleteId != null && p.athleteName != null && p.teamId != null) GamePlayer(p.athleteId, p.athleteName, p.teamId) else null
            }
            .distinctBy { it.id }
            .sortedBy { it.name }
    }
}

/** Which plays of a game to show. Every field null or empty means "all". [periods] 5 means any overtime. */
data class PlayFilter(
    val team: HomeAway? = null,
    val playerId: String? = null,
    val made: Boolean? = null,
    val shotsOnly: Boolean = false,
    val periods: List<Int> = emptyList(),
    val pointsAttempted: Int? = null,
    val zones: List<ShotZone> = emptyList(),
) {
    val isEmpty: Boolean get() = this == PlayFilter()
}
