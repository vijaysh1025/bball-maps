package dev.bballmaps.domain.model

enum class Position(val label: String) { PG("Point guard"), SG("Shooting guard"), SF("Small forward"), PF("Power forward"), C("Center") }

enum class PlanStatus { DRAFT, SUBMITTED }

/** A game on the schedule, finished or not. [startTime] is ISO-8601 with an offset. */
data class ScheduledGame(
    val id: String,
    val startTime: String,
    val date: String,
    val isFinal: Boolean,
    val homeTeam: Team?,
    val awayTeam: Team?,
) {
    /** The other team, from [teamId]'s side. */
    fun opponentOf(teamId: String): Team? = if (homeTeam?.id == teamId) awayTeam else homeTeam

    fun isHome(teamId: String): Boolean = homeTeam?.id == teamId
}

/** One of our players in a plan: their position and whom they defend. */
data class Assignment(
    val player: Player,
    val position: Position?,
    val primaryOpponent: Player?,
    val secondaryOpponent: Player?,
)

/** Whether an assigned player has opened the submitted plan. */
data class PlanViewer(
    val player: Player,
    /** False when no approved account is linked to this player. */
    val hasAccount: Boolean,
    val lastViewedAt: String?,
    val viewCount: Int,
    /** Opened since the plan was last submitted. */
    val seenLatest: Boolean,
)

data class GamePlan(
    val id: String,
    val status: PlanStatus,
    val submittedAt: String?,
    val updatedAt: String,
    val game: ScheduledGame?,
    val team: Team?,
    val opponent: Team?,
    val assignments: List<Assignment>,
    /** The signed-in player's own assignment; null for coaches. */
    val myAssignment: Assignment?,
    /** Who has opened the plan; coaches only. */
    val viewers: List<PlanViewer>,
)

/** One row of the coach's assignments board while it is being edited. Ids only. */
data class AssignmentDraft(
    val playerId: String,
    val position: Position? = null,
    val primaryOpponentId: String? = null,
    val secondaryOpponentId: String? = null,
) {
    val isEmpty: Boolean get() = position == null && primaryOpponentId == null && secondaryOpponentId == null
}

/** How a player has been used over the team's last games. */
data class RotationPlayer(
    val player: Player,
    val games: Int,
    val starts: Int,
    val minutesPerGame: Double?,
    val shotsPerGame: Double,
    /** A regular starter lately. */
    val isStarter: Boolean,
)
