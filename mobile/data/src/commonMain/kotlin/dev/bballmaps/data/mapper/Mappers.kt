package dev.bballmaps.data.mapper

import com.apollographql.apollo.api.Optional
import dev.bballmaps.data.graphql.AskQuery
import dev.bballmaps.data.graphql.GameQuery
import dev.bballmaps.data.graphql.ShotChartQuery
import dev.bballmaps.data.graphql.TopPlayersQuery
import dev.bballmaps.data.graphql.fragment.GameAnswerFields
import dev.bballmaps.data.graphql.fragment.GameFields
import dev.bballmaps.data.graphql.fragment.PlayerFields
import dev.bballmaps.data.graphql.fragment.TeamFields
import dev.bballmaps.data.graphql.type.AskScreen as GqlAskScreen
import dev.bballmaps.data.graphql.type.ChartViewKind
import dev.bballmaps.data.graphql.type.Conference as GqlConference
import dev.bballmaps.data.graphql.type.HomeAway as GqlHomeAway
import dev.bballmaps.data.graphql.type.SeasonType
import dev.bballmaps.data.graphql.type.ShotFilterInput
import dev.bballmaps.data.graphql.type.ShotZone as GqlShotZone
import dev.bballmaps.domain.model.AskReply
import dev.bballmaps.domain.model.AskScreen
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.ChartView
import dev.bballmaps.domain.model.Conference
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.GameAnswer
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.HomeAway
import dev.bballmaps.domain.model.Play
import dev.bballmaps.domain.model.PlayShot
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.PlayerVolume
import dev.bballmaps.domain.model.Shot
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.model.ShotTotals
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.domain.model.TargetKind
import dev.bballmaps.domain.model.Team
import dev.bballmaps.domain.model.TeamRef
import dev.bballmaps.domain.model.ZoneSplit

// GraphQL (generated) -> domain. Enums map by name; a value the server added later maps to a safe default.

internal fun TeamFields.toDomain() = Team(
    id = id,
    abbreviation = abbreviation,
    displayName = displayName,
    shortName = shortName,
    location = location,
    colorHex = color,
    logoUrl = logoUrl,
    conference = conference?.toDomain(),
)

internal fun GqlConference.toDomain(): Conference? = when (this) {
    GqlConference.EAST -> Conference.EAST
    GqlConference.WEST -> Conference.WEST
    else -> null
}

internal fun PlayerFields.toDomain() = Player(
    id = id,
    fullName = fullName,
    position = position,
    jersey = jersey,
    headshotUrl = headshotUrl,
    team = team?.let { TeamRef(it.id, it.abbreviation, it.color) },
)

internal fun TopPlayersQuery.TopPlayer.toDomain() = PlayerVolume(player.playerFields.toDomain(), attempts, fgPct)

internal fun GqlShotZone.toDomain(): ShotZone = ShotZone.entries.firstOrNull { it.name == rawValue } ?: ShotZone.UNKNOWN

internal fun GqlHomeAway.toDomain(): HomeAway? = when (this) {
    GqlHomeAway.HOME -> HomeAway.HOME
    GqlHomeAway.AWAY -> HomeAway.AWAY
    else -> null
}

internal fun ShotChartQuery.ShotChart.toDomain() = ShotChart(
    games = games,
    totals = with(totals) { ShotTotals(attempts, makes, fgPct, threeAttempts, fg3Pct, efgPct, points) },
    zones = zones.map { ZoneSplit(it.zone.toDomain(), it.attempts, it.makes, it.fgPct) },
    leagueFgPct = leagueBaseline.associate { it.zone.toDomain() to it.fgPct },
    shots = shots.map {
        Shot(
            id = it.id, x = it.x, y = it.y, made = it.made, pointsAttempted = it.pointsAttempted,
            zone = it.zone.toDomain(), period = it.period, clock = it.clock, shotType = it.shotType,
            distanceFt = it.distanceFt, gameDate = it.gameDate, opponent = it.opponent, shooterName = it.shooterName,
            assisterName = it.assisterName,
        )
    },
)

/**
 * The chart request: regular season, the target's team or player, and the chips that are on. On a
 * team chart a player filter keeps the team and narrows to that player's shots.
 */
internal fun shotFilterInput(target: ChartTarget, season: Int, f: ChartFilter) = ShotFilterInput(
    season = season,
    seasonType = Optional.present(SeasonType.REGULAR),
    playerId = Optional.presentIfNotNull(if (target.kind == TargetKind.PLAYER) target.id else f.playerId),
    teamId = Optional.presentIfNotNull(target.id.takeIf { target.kind == TargetKind.TEAM }),
    made = Optional.presentIfNotNull(f.made),
    periods = Optional.presentIfNotNull(f.periods),
    lastNGames = Optional.presentIfNotNull(f.lastNGames),
    zones = Optional.presentIfNotNull(f.zones.takeIf { it.isNotEmpty() }?.map { GqlShotZone.safeValueOf(it.name) }),
    assisted = Optional.presentIfNotNull(f.assisted),
)

internal fun GameFields.toDomain() = GameSummary(
    id = id,
    date = date,
    homeScore = homeScore,
    awayScore = awayScore,
    homeTeam = homeTeam?.teamFields?.toDomain(),
    awayTeam = awayTeam?.teamFields?.toDomain(),
)

internal fun GameQuery.Game.toDomain() = Game(
    summary = gameFields.toDomain(),
    plays = plays.map { p ->
        Play(
            id = p.id, sequence = p.sequence, period = p.period, clock = p.clock, teamId = p.teamId,
            athleteId = p.athleteId, athleteName = p.athleteName, type = p.type, text = p.text,
            scoringPlay = p.scoringPlay, scoreValue = p.scoreValue, shootingPlay = p.shootingPlay,
            pointsAttempted = p.pointsAttempted, homeScore = p.homeScore, awayScore = p.awayScore,
            shot = p.shot?.let { s -> PlayShot(s.id, s.x, s.y, s.made, s.zone.toDomain(), s.distanceFt, s.pointsAttempted) },
        )
    },
)

internal fun GameAnswerFields.toDomain() = GameAnswer(
    answer = answer,
    team = team?.toDomain(),
    playerId = playerId,
    made = made,
    periods = periods,
    pointsAttempted = pointsAttempted,
    zones = zones.map { it.toDomain() },
    highlightPlayIds = highlightPlayIds,
    focusPlayId = focusPlayId,
)

internal fun AskQuery.Ask.toDomain() = AskReply(
    answer = answer,
    screen = when (screen) {
        GqlAskScreen.TEAM -> AskScreen.TEAM
        GqlAskScreen.PLAYER -> AskScreen.PLAYER
        GqlAskScreen.GAME -> AskScreen.GAME
        else -> AskScreen.HOME
    },
    team = team?.teamFields?.toDomain(),
    player = player?.playerFields?.toDomain(),
    gameId = gameId,
    chartFilter = ChartFilter(made = made, period = period, lastNGames = lastNGames),
    view = if (view == ChartViewKind.ZONES) ChartView.ZONES else ChartView.DOTS,
    gameAnswer = gameAnswer?.gameAnswerFields?.toDomain(),
)
