package dev.bballmaps.domain.usecase

import dev.bballmaps.core.AppError
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Position
import dev.bballmaps.domain.model.ScheduledGame
import dev.bballmaps.domain.repository.PlanRepository

/** A team's games that have not finished, soonest first: the first is the next game. */
class GetUpcomingGamesUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(teamId: String): AppResult<List<ScheduledGame>> = repository.upcomingGames(teamId)
}

class GetScheduledGameUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(gameId: String): AppResult<ScheduledGame> = repository.game(gameId)
}

/** A team's current roster, by position then name. */
class GetRosterUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(teamId: String): AppResult<List<Player>> = when (val r = repository.roster(teamId)) {
        is AppResult.Success -> AppResult.Success(r.value.sortedWith(compareBy({ positionOrder(it.position) }, { it.fullName })))
        is AppResult.Failure -> r
    }

    private fun positionOrder(p: String?): Int = when (p?.uppercase()) {
        "PG" -> 0; "SG" -> 1; "G" -> 2; "SF" -> 3; "F" -> 4; "PF" -> 5; "C" -> 6; else -> 7
    }
}

class GetCoachPlanUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(gameId: String): AppResult<GamePlan?> = repository.coachPlan(gameId)
}

/** Rules for the assignments board, checked before anything is sent. */
object AssignmentRules {
    /** The rows worth saving: any row with a position or a matchup. */
    fun toSave(drafts: List<AssignmentDraft>): List<AssignmentDraft> = drafts.filterNot { it.isEmpty }

    /** Why these rows can't be saved, or null if they can. [names] maps player ids to names for the message. */
    fun problem(drafts: List<AssignmentDraft>, names: Map<String, String>): String? {
        for (d in toSave(drafts)) {
            val name = names[d.playerId] ?: "A player"
            if (d.primaryOpponentId != null && d.primaryOpponentId == d.secondaryOpponentId) {
                return "$name has the same primary and secondary matchup"
            }
            if (d.secondaryOpponentId != null && d.primaryOpponentId == null) {
                return "$name has a secondary matchup but no primary"
            }
        }
        return null
    }

    /** Why the plan can't be submitted yet, or null if it can. */
    fun submitProblem(drafts: List<AssignmentDraft>, names: Map<String, String>): String? {
        problem(drafts, names)?.let { return it }
        val rows = toSave(drafts)
        if (rows.isEmpty()) return "Assign at least one player before submitting"
        if (rows.none { it.primaryOpponentId != null }) return "Give at least one player a primary matchup"
        return null
    }

    /** The starting five's positions that nobody has been given yet. */
    fun missingPositions(drafts: List<AssignmentDraft>): List<Position> {
        val taken = drafts.mapNotNull { it.position }.toSet()
        return Position.entries.filter { it !in taken }
    }

    /** Opposing players no one is assigned to as a primary matchup. */
    fun unguarded(drafts: List<AssignmentDraft>, opponents: List<Player>): List<Player> {
        val guarded = drafts.mapNotNull { it.primaryOpponentId }.toSet()
        return opponents.filter { it.id !in guarded }
    }
}

class SaveAssignmentsUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(gameId: String, drafts: List<AssignmentDraft>, names: Map<String, String>): AppResult<GamePlan> {
        AssignmentRules.problem(drafts, names)?.let { return AppResult.Failure(AppError.Server(it)) }
        return repository.saveAssignments(gameId, AssignmentRules.toSave(drafts))
    }
}

/** Saves the board as it stands, then publishes it to the players. */
class SubmitPlanUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(gameId: String, drafts: List<AssignmentDraft>, names: Map<String, String>): AppResult<GamePlan> {
        AssignmentRules.submitProblem(drafts, names)?.let { return AppResult.Failure(AppError.Server(it)) }
        val saved = repository.saveAssignments(gameId, AssignmentRules.toSave(drafts))
        if (saved is AppResult.Failure) return saved
        return repository.submitPlan(gameId)
    }
}

/** The submitted plan for a player, counted as viewed when there is one. */
class OpenPlayerPlanUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(gameId: String): AppResult<GamePlan?> {
        val plan = repository.playerPlan(gameId)
        if (plan is AppResult.Success && plan.value != null) repository.markPlanViewed(gameId)
        return plan
    }
}

/** Whether a player has a plan to open, without counting it as viewed. */
class PeekPlayerPlanUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(gameId: String): AppResult<GamePlan?> = repository.playerPlan(gameId)
}
