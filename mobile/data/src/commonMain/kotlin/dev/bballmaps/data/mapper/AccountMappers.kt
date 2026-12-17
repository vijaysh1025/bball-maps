package dev.bballmaps.data.mapper

import com.apollographql.apollo.api.Optional
import dev.bballmaps.data.graphql.RotationQuery
import dev.bballmaps.data.graphql.fragment.AssignmentFields
import dev.bballmaps.data.graphql.fragment.LinkFields
import dev.bballmaps.data.graphql.fragment.MeFields
import dev.bballmaps.data.graphql.fragment.PlanFields
import dev.bballmaps.data.graphql.fragment.ScheduledGameFields
import dev.bballmaps.data.graphql.type.AssignmentInput
import dev.bballmaps.data.graphql.type.LinkStatus as GqlLinkStatus
import dev.bballmaps.data.graphql.type.PlanStatus as GqlPlanStatus
import dev.bballmaps.data.graphql.type.Position as GqlPosition
import dev.bballmaps.data.graphql.type.Role as GqlRole
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.Assignment
import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.model.LinkStatus
import dev.bballmaps.domain.model.Me
import dev.bballmaps.domain.model.PlanStatus
import dev.bballmaps.domain.model.PlanViewer
import dev.bballmaps.domain.model.Position
import dev.bballmaps.domain.model.Role
import dev.bballmaps.domain.model.RotationPlayer
import dev.bballmaps.domain.model.ScheduledGame

internal fun GqlRole.toDomain(): Role = if (this == GqlRole.COACH) Role.COACH else Role.PLAYER

internal fun Role.toGql(): GqlRole = if (this == Role.COACH) GqlRole.COACH else GqlRole.PLAYER

internal fun GqlLinkStatus.toDomain(): LinkStatus = LinkStatus.entries.firstOrNull { it.name == rawValue } ?: LinkStatus.PENDING

internal fun GqlPosition.toDomain(): Position? = Position.entries.firstOrNull { it.name == rawValue }

internal fun Position.toGql(): GqlPosition = GqlPosition.safeValueOf(name)

internal fun LinkFields.toDomain() = AccountLink(
    id = id,
    role = role.toDomain(),
    status = status.toDomain(),
    displayName = displayName,
    email = email,
    team = team?.teamFields?.toDomain(),
    player = player?.playerFields?.toDomain(),
)

internal fun MeFields.toDomain() = Me(email = email, isAdmin = isAdmin, link = link?.linkFields?.toDomain())

internal fun ScheduledGameFields.toDomain() = ScheduledGame(
    id = id,
    startTime = startTime,
    date = date,
    isFinal = isFinal,
    homeTeam = homeTeam?.teamFields?.toDomain(),
    awayTeam = awayTeam?.teamFields?.toDomain(),
)

private fun AssignmentFields.toDomain(): Assignment? = player?.playerFields?.toDomain()?.let { p ->
    Assignment(
        player = p,
        position = position?.toDomain(),
        primaryOpponent = primaryOpponent?.playerFields?.toDomain(),
        secondaryOpponent = secondaryOpponent?.playerFields?.toDomain(),
    )
}

internal fun PlanFields.toDomain() = GamePlan(
    id = id,
    status = if (status == GqlPlanStatus.SUBMITTED) PlanStatus.SUBMITTED else PlanStatus.DRAFT,
    submittedAt = submittedAt,
    updatedAt = updatedAt,
    game = game?.scheduledGameFields?.toDomain(),
    team = team?.teamFields?.toDomain(),
    opponent = opponent?.teamFields?.toDomain(),
    assignments = assignments.mapNotNull { it.assignmentFields.toDomain() },
    myAssignment = myAssignment?.assignmentFields?.toDomain(),
    viewers = viewers.orEmpty().map {
        PlanViewer(
            player = it.player.playerFields.toDomain(),
            hasAccount = it.hasAccount,
            lastViewedAt = it.lastViewedAt,
            viewCount = it.viewCount,
            seenLatest = it.seenLatest,
        )
    },
)

internal fun AssignmentDraft.toGql() = AssignmentInput(
    playerId = playerId,
    position = Optional.presentIfNotNull(position?.toGql()),
    primaryOpponentId = Optional.presentIfNotNull(primaryOpponentId),
    secondaryOpponentId = Optional.presentIfNotNull(secondaryOpponentId),
)

internal fun RotationQuery.Rotation.toDomain() = RotationPlayer(
    player = player.playerFields.toDomain(),
    games = games,
    starts = starts,
    minutesPerGame = minutesPerGame,
    shotsPerGame = shotsPerGame,
    isStarter = isStarter,
)
