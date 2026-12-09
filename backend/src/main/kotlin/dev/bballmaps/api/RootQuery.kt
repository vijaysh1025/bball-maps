package dev.bballmaps.api

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.scalars.ID
import com.expediagroup.graphql.server.operations.Query
import dev.bballmaps.Config

class RootQuery : Query {
    @GraphQLDescription("ESPN season year of the latest season with games, e.g. 2027 for 2026-27")
    fun currentSeason(): Int = Repo.seasons().first()

    fun seasons(): List<Int> = Repo.seasons()

    fun teams(conference: Conference? = null): List<Team> =
        Repo.teams().filter { conference == null || it.conference == conference }

    fun team(id: ID): Team? = Repo.team(id.value)

    fun player(id: ID): Player? = Repo.player(id.value)

    fun search(query: String, first: Int? = null): SearchResults = Repo.search(query, (first ?: 10).coerceIn(1, 50))

    @GraphQLDescription("Players with the most field-goal attempts this season")
    fun topPlayers(season: Int? = null, first: Int? = null): List<PlayerVolume> =
        Repo.topPlayers(season ?: Config.currentSeason(), (first ?: 20).coerceIn(1, 100))

    fun shotChart(filter: ShotFilter): ShotChart = Repo.shotChart(filter)
}
