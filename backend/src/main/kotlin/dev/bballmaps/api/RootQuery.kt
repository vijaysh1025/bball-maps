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

    fun game(id: ID): Game? = Repo.game(id.value)

    @GraphQLDescription("Ingested games, newest first. Pass a team or a player to get only their games.")
    fun games(season: Int? = null, teamId: ID? = null, playerId: ID? = null, first: Int? = null): List<Game> =
        Repo.games(season ?: Config.currentSeason(), teamId?.value, playerId?.value, (first ?: 20).coerceIn(1, 100))

    @GraphQLDescription(
        "Ask a plain-English question about one game. Returns filters and highlights for the game screen. " +
            "`current` optionally describes what the screen shows now, for follow-up questions.",
    )
    suspend fun askGame(gameId: ID, question: String, current: String? = null): GameAnswer =
        AskGame.ask(gameId.value, question, current)

    @GraphQLDescription(
        "Ask the app anything in plain English. Returns the screen to open (team, player or game) and what to " +
            "show there. `context` describes the current screen; `gameId` is the game on screen, if any.",
    )
    suspend fun ask(question: String, context: String? = null, gameId: ID? = null): AskResult =
        Ask.ask(question, context, gameId?.value)
}
