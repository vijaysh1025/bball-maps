package dev.bballmaps.domain

import dev.bballmaps.domain.model.Conference
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.Play
import dev.bballmaps.domain.model.PlayShot
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.domain.model.Team
import dev.bballmaps.domain.model.TeamRef

val celtics = Team("2", "BOS", "Boston Celtics", "Celtics", "Boston", "008348", "bos.png", Conference.EAST)
val lakers = Team("13", "LAL", "Los Angeles Lakers", "Lakers", "Los Angeles", "552583", "lal.png", Conference.WEST)
val tatum = Player("4065648", "Jayson Tatum", "SF", "0", "tatum.png", TeamRef("2", "BOS", "008348"))

fun play(
    id: String,
    period: Int = 1,
    teamId: String? = celtics.id,
    athleteId: String? = tatum.id,
    athleteName: String? = tatum.fullName,
    made: Boolean? = null,
    points: Int = 2,
    zone: ShotZone = ShotZone.MIDRANGE,
) = Play(
    id = id, sequence = id.hashCode(), period = period, clock = "10:00", teamId = teamId,
    athleteId = athleteId, athleteName = athleteName, type = if (made == null) "Rebound" else "Jump Shot",
    text = id, scoringPlay = made == true, scoreValue = if (made == true) points else 0,
    shootingPlay = made != null, pointsAttempted = if (made == null) 0 else points, homeScore = 0, awayScore = 0,
    shot = made?.let { PlayShot("s$id", 10.0, 10.0, it, zone, 15, points) },
)

fun game(vararg plays: Play) = Game(
    GameSummary("401", "2026-12-15", homeScore = 110, awayScore = 102, homeTeam = celtics, awayTeam = lakers),
    plays.toList(),
)
