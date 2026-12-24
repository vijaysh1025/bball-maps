package dev.bballmaps.api

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.scalars.ID
import com.expediagroup.graphql.server.operations.Mutation
import dev.bballmaps.Config
import dev.bballmaps.auth.Auth
import graphql.schema.DataFetchingEnvironment

class RootMutation : Mutation {
    @GraphQLDescription("Sends a 6-digit sign-in code to the email (in local development it may be returned as devCode instead)")
    fun requestLoginCode(email: String, env: DataFetchingEnvironment): LoginCodeResult {
        Limits.requestCode.check(env.clientAddress())
        val code = Auth.requestCode(email)
        return LoginCodeResult(sent = true, devCode = code.takeIf { Config.devLoginCodes })
    }

    @GraphQLDescription("Exchanges a sign-in code for a session token")
    fun verifyLoginCode(email: String, code: String, env: DataFetchingEnvironment): SignInResult {
        Limits.verifyCode.check(env.clientAddress())
        val (token, principal) = Auth.verifyCode(email, code)
        return SignInResult(token, Accounts.me(principal))
    }

    fun signOut(env: DataFetchingEnvironment): Boolean {
        env.token()?.let(Auth::signOut)
        return true
    }

    @GraphQLDescription(
        "Asks to link the account to a real person. PLAYER: personId is a player on the team's roster. " +
            "COACH: personId is a listed coach, or leave it out and give name for unlisted staff.",
    )
    fun requestLink(role: Role, teamId: ID, personId: ID? = null, name: String? = null, env: DataFetchingEnvironment): AccountLink =
        Accounts.request(env.principal(), role, teamId.value, personId?.value, name)

    @GraphQLDescription("Approves or rejects a pending link")
    fun decideLink(linkId: ID, approve: Boolean, env: DataFetchingEnvironment): AccountLink =
        Accounts.decide(env.principal(), linkId.value, approve)

    @GraphQLDescription("Removes the signed-in user's link so they can ask for another")
    fun removeMyLink(env: DataFetchingEnvironment): Boolean = Accounts.removeMine(env.principal())

    @GraphQLDescription("Replaces the plan's assignments for a game. Coaches only.")
    fun saveAssignments(gameId: ID, assignments: List<AssignmentInput>, env: DataFetchingEnvironment): GamePlan =
        Plans.save(env.principal(), gameId.value, assignments)

    @GraphQLDescription("Publishes the plan to the team's players. Coaches only.")
    fun submitPlan(gameId: ID, env: DataFetchingEnvironment): GamePlan = Plans.submit(env.principal(), gameId.value)

    @GraphQLDescription("Records that the signed-in player opened the plan. Players only.")
    fun markPlanViewed(gameId: ID, env: DataFetchingEnvironment): Boolean = Plans.markViewed(env.principal(), gameId.value)
}
