package dev.bballmaps.api

import com.expediagroup.graphql.server.ktor.KtorGraphQLContextFactory
import dev.bballmaps.Config
import dev.bballmaps.auth.Auth
import dev.bballmaps.auth.Principal
import dev.bballmaps.auth.UserError
import graphql.GraphQLContext
import graphql.schema.DataFetchingEnvironment
import io.ktor.server.request.ApplicationRequest
import io.ktor.server.request.header

/** Puts the signed-in user (from `Authorization: Bearer <token>`) into every GraphQL request. */
class RequestContextFactory : KtorGraphQLContextFactory() {
    override suspend fun generateContext(request: ApplicationRequest): GraphQLContext {
        val token = request.header("Authorization")?.removePrefix("Bearer ")?.trim()?.takeIf { it.isNotEmpty() }
        val builder = GraphQLContext.newContext()
        val forwarded = request.headers.getAll("X-Forwarded-For").orEmpty()
        builder.of(CLIENT_ADDRESS, clientAddress(request.local.remoteAddress, forwarded, Config.trustedProxies))
        token?.let { builder.of(TOKEN, it) }
        token?.let(Auth::principal)?.let { builder.of(PRINCIPAL, it) }
        return builder.build()
    }

    companion object {
        const val TOKEN = "token"
        const val CLIENT_ADDRESS = "clientAddress"
        const val PRINCIPAL = "principal"
    }
}

fun DataFetchingEnvironment.principalOrNull(): Principal? = graphQlContext.get(RequestContextFactory.PRINCIPAL)

fun DataFetchingEnvironment.principal(): Principal = principalOrNull() ?: throw UserError("Sign in first")

fun DataFetchingEnvironment.token(): String? = graphQlContext.get(RequestContextFactory.TOKEN)

fun DataFetchingEnvironment.clientAddress(): String = graphQlContext.get(RequestContextFactory.CLIENT_ADDRESS)
