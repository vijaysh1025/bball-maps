package dev.bballmaps.domain.usecase

import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.Play
import dev.bballmaps.domain.model.PlayFilter
import dev.bballmaps.domain.repository.GameRepository

class GetGameUseCase(private val repository: GameRepository) {
    suspend operator fun invoke(id: String): AppResult<Game> = repository.getGame(id)
}

/** The plays of [game] that [filter] lets through, in game order. */
class FilterPlaysUseCase {
    operator fun invoke(game: Game, filter: PlayFilter): List<Play> =
        if (filter.isEmpty) game.plays else game.plays.filter { matches(game, it, filter) }

    private fun matches(game: Game, p: Play, f: PlayFilter): Boolean {
        if (f.team != null && p.teamId != game.summary.teamId(f.team)) return false
        if (f.playerId != null && p.athleteId != f.playerId) return false
        if (f.periods.isNotEmpty() && p.period !in f.periods && !(5 in f.periods && p.period > 4)) return false
        if (f.shotsOnly && !p.shootingPlay) return false
        if (f.made != null && (!p.shootingPlay || p.scoringPlay != f.made)) return false
        val shot = p.shot
        if (f.pointsAttempted != null && shot?.pointsAttempted != f.pointsAttempted) return false
        if (f.zones.isNotEmpty() && shot?.zone !in f.zones) return false
        return true
    }
}

/**
 * The game screen in words, sent along with a question so Claude can handle "this game" and
 * follow-ups like "now only threes".
 */
class DescribeGameScreenUseCase {
    operator fun invoke(game: Game, filter: PlayFilter, highlightIds: Set<String>, lastQuestion: String?): String {
        val g = game.summary
        val away = g.awayTeam?.abbreviation ?: "AWAY"
        val home = g.homeTeam?.abbreviation ?: "HOME"
        val header = "Game ${g.id}, ${g.date}: $away ${g.awayScore ?: ""} @ $home ${g.homeScore ?: ""}"
        val screen = describeScreen(game, filter, highlightIds, lastQuestion)
        return if (screen == null) header else "$header. Screen: $screen"
    }

    private fun describeScreen(game: Game, f: PlayFilter, highlightIds: Set<String>, lastQuestion: String?): String? {
        if (f.isEmpty && highlightIds.isEmpty()) return null
        val parts = buildList {
            f.team?.let { add("team ${it.name}") }
            f.playerId?.let { id -> add("player ${game.players.firstOrNull { it.id == id }?.name ?: ""} ($id)") }
            f.made?.let { add(if (it) "makes only" else "misses only") }
            if (f.shotsOnly) add("shots only")
            if (f.periods.isNotEmpty()) add("periods ${f.periods.joinToString()}")
            f.pointsAttempted?.let { add("$it-point attempts") }
            if (f.zones.isNotEmpty()) add("zones ${f.zones.joinToString { it.label }}")
            if (highlightIds.isNotEmpty()) add("${highlightIds.size} highlighted plays")
            lastQuestion?.takeIf { it.isNotBlank() }?.let { add("after the question \"$it\"") }
        }
        return parts.joinToString("; ")
    }
}
