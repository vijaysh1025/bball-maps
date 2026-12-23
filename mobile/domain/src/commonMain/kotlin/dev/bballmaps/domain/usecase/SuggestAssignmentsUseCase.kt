package dev.bballmaps.domain.usecase

import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.Position
import dev.bballmaps.domain.model.RotationPlayer
import dev.bballmaps.domain.repository.PlanRepository
import kotlin.math.abs

/** A starting board: who starts and who comes off the bench on each side, and the matchups that follow. */
data class SuggestedBoard(
    /** One row per player of ours: starters first (PG to C), then the bench, most-used first. */
    val drafts: List<AssignmentDraft>,
    val ourStarters: Set<String>,
    val theirStarters: Set<String>,
)

/**
 * Pre-fills the assignments board from recent rotations. Our five starters get distinct positions
 * (PG to C) from their listed positions, and each guards the opposing starter at the same spot, with
 * the closest-position opposing reserve as the secondary. Our reserves who have played lately take
 * the opposing reserves by closest position, with the opposing starter at their spot as secondary.
 * Players who haven't played lately are left blank.
 */
object AssignmentSuggester {
    private val order = Position.entries

    /** Spots a listed position can fill, best first. ESPN often lists only G, F or C. */
    fun preferences(listed: String?): List<Position> = when (listed?.uppercase()) {
        "PG" -> listOf(Position.PG, Position.SG)
        "SG" -> listOf(Position.SG, Position.PG, Position.SF)
        "G" -> listOf(Position.PG, Position.SG, Position.SF)
        "SF" -> listOf(Position.SF, Position.SG, Position.PF)
        "GF", "G-F", "F-G" -> listOf(Position.SG, Position.SF)
        "F" -> listOf(Position.SF, Position.PF, Position.SG, Position.C)
        "PF" -> listOf(Position.PF, Position.C, Position.SF)
        "FC", "F-C", "C-F" -> listOf(Position.PF, Position.C)
        "C" -> listOf(Position.C, Position.PF)
        else -> order
    }

    private fun natural(listed: String?): Position = preferences(listed).first()

    private fun distance(a: Position, b: Position) = abs(order.indexOf(a) - order.indexOf(b))

    /** The five starters: those flagged as starters, topped up from the most-used. */
    fun starters(rotation: List<RotationPlayer>): List<RotationPlayer> {
        val flagged = rotation.filter { it.isStarter }.take(5)
        return (flagged + rotation.filter { it !in flagged && it.games > 0 }).take(5)
    }

    /** Distinct spots for up to five starters; the most constrained pick first. */
    fun slots(starters: List<RotationPlayer>): Map<String, Position> {
        val taken = mutableMapOf<String, Position>()
        for (p in starters.sortedBy { preferences(it.player.position).size }) {
            val free = order.filter { it !in taken.values }
            val pick = preferences(p.player.position).firstOrNull { it in free } ?: free.firstOrNull() ?: continue
            taken[p.player.id] = pick
        }
        return taken
    }

    fun suggest(ours: List<RotationPlayer>, theirs: List<RotationPlayer>): SuggestedBoard {
        val ourStart = starters(ours)
        val theirStart = starters(theirs)
        val ourSlots = slots(ourStart)
        val theirSlots = slots(theirStart)
        val theirBySlot = theirSlots.entries.associate { (id, pos) -> pos to id }
        val theirBench = theirs.filter { t -> theirStart.none { it.player.id == t.player.id } && t.games > 0 }

        fun closestReserve(pos: Position, avoid: Set<String>): String? =
            (theirBench.filter { it.player.id !in avoid }.ifEmpty { theirBench })
                .minByOrNull { distance(natural(it.player.position), pos) }?.player?.id

        val starterRows = ourStart.sortedBy { order.indexOf(ourSlots[it.player.id] ?: Position.C) }.map { p ->
            val pos = ourSlots[p.player.id]
            AssignmentDraft(
                playerId = p.player.id,
                position = pos,
                primaryOpponentId = pos?.let { theirBySlot[it] },
                secondaryOpponentId = pos?.let { closestReserve(it, emptySet()) },
            )
        }

        val used = mutableSetOf<String>()
        val benchRows = ours.filter { o -> ourStart.none { it.player.id == o.player.id } }.map { p ->
            if (p.games == 0) return@map AssignmentDraft(p.player.id)
            val pos = natural(p.player.position)
            val primary = closestReserve(pos, used)?.also { used += it }
            val secondary = theirBySlot[pos]?.takeIf { it != primary }
            AssignmentDraft(p.player.id, pos, primary, if (primary == null) null else secondary)
        }

        return SuggestedBoard(
            drafts = starterRows + benchRows,
            ourStarters = ourStart.map { it.player.id }.toSet(),
            theirStarters = theirStart.map { it.player.id }.toSet(),
        )
    }
}

/** Both teams' recent rotations and a suggested board built from them. */
class SuggestAssignmentsUseCase(private val repository: PlanRepository) {
    suspend operator fun invoke(teamId: String, opponentId: String): AppResult<SuggestedBoard> {
        val ours = repository.rotation(teamId)
        if (ours is AppResult.Failure) return ours
        val theirs = repository.rotation(opponentId)
        if (theirs is AppResult.Failure) return theirs
        return AppResult.Success(
            AssignmentSuggester.suggest((ours as AppResult.Success).value, (theirs as AppResult.Success).value),
        )
    }
}
