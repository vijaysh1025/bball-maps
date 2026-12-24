package dev.bballmaps.api

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.scalars.ID
import com.expediagroup.graphql.server.operations.Query
import dev.bballmaps.Config
import dev.bballmaps.auth.UserError
import graphql.schema.DataFetchingEnvironment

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
    suspend fun askGame(gameId: ID, question: String, current: String? = null, env: DataFetchingEnvironment): GameAnswer {
        allowAsk(env)
        return AskGame.ask(gameId.value, question, current)
    }

    @GraphQLDescription(
        "Ask the app anything in plain English. Returns the screen to open (team, player or game) and what to " +
            "show there. `context` describes the current screen; `gameId` is the game on screen, if any.",
    )
    suspend fun ask(question: String, context: String? = null, gameId: ID? = null, env: DataFetchingEnvironment): AskResult {
        allowAsk(env)
        return Ask.ask(question, context, gameId?.value)
    }

    /** Each question costs money, so only approved coaches and players may ask, within an hourly limit. */
    private fun allowAsk(env: DataFetchingEnvironment) {
        val user = env.principal()
        Accounts.approved(user) ?: throw UserError("Only approved coaches and players can ask")
        Limits.ask.check(user.userId.toString())
    }

    // --- accounts and game plans ---

    @GraphQLDescription("The signed-in user, or null without a valid token")
    fun me(env: DataFetchingEnvironment): Me? = env.principalOrNull()?.let { Accounts.me(it) }

    @GraphQLDescription("Coaching staff ESPN lists (usually the head coach), for linking a coach account")
    fun coaches(teamId: ID? = null): List<Coach> = Accounts.coaches(teamId?.value)

    @GraphQLDescription("Link requests the signed-in user may decide: all for an admin, their team's players for a coach")
    fun pendingLinks(env: DataFetchingEnvironment): List<AccountLink> = Accounts.pending(env.principal())

    @GraphQLDescription("A team's games that have not finished, soonest first. The first one is the next game.")
    fun upcomingGames(teamId: ID, first: Int? = null): List<Game> =
        Plans.upcomingGames(teamId.value, (first ?: 10).coerceIn(1, 50))

    @GraphQLDescription("A team's roster, most-used first, with recent starts and minutes. Default: last 10 games.")
    fun rotation(teamId: ID, lastNGames: Int? = null): List<RotationPlayer> =
        Plans.rotation(teamId.value, (lastNGames ?: 10).coerceIn(1, 82))

    @GraphQLDescription("The coach's plan for a game (null until first saved). Coaches only.")
    fun gamePlan(gameId: ID, env: DataFetchingEnvironment): GamePlan? = Plans.coachPlan(env.principal(), gameId.value)

    @GraphQLDescription("The submitted plan for the player's team (null if none yet). Players only.")
    fun myPlan(gameId: ID, env: DataFetchingEnvironment): GamePlan? = Plans.playerPlan(env.principal(), gameId.value)
}
