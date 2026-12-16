package dev.bballmaps.domain.usecase

import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.League
import dev.bballmaps.domain.model.PlayerVolume
import dev.bballmaps.domain.model.SearchResults
import dev.bballmaps.domain.repository.LeagueRepository

/** The current season and its teams. */
class GetLeagueUseCase(private val repository: LeagueRepository) {
    suspend operator fun invoke(): AppResult<League> = repository.getLeague()
}

/** The players who took the most shots in [season]. */
class GetTopPlayersUseCase(private val repository: LeagueRepository) {
    suspend operator fun invoke(season: Int): AppResult<List<PlayerVolume>> = repository.getTopPlayers(season)
}

/** Teams and players whose names match [query]. Under [MIN_LENGTH] characters there is nothing to search. */
class SearchUseCase(private val repository: LeagueRepository) {
    suspend operator fun invoke(query: String): AppResult<SearchResults>? {
        val q = query.trim()
        if (!isSearchable(q)) return null
        return repository.search(q)
    }

    companion object {
        const val MIN_LENGTH = 2
        fun isSearchable(query: String) = query.trim().length >= MIN_LENGTH
    }
}
