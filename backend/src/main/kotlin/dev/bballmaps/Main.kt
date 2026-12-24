package dev.bballmaps

import com.expediagroup.graphql.server.ktor.GraphQL
import com.expediagroup.graphql.server.ktor.graphQLGetRoute
import com.expediagroup.graphql.server.ktor.graphQLPostRoute
import com.expediagroup.graphql.server.ktor.graphQLSDLRoute
import com.expediagroup.graphql.server.ktor.graphiQLRoute
import dev.bballmaps.api.Accounts
import dev.bballmaps.api.ErrorHandler
import dev.bballmaps.api.RequestContextFactory
import dev.bballmaps.api.RootMutation
import dev.bballmaps.api.RootQuery
import dev.bballmaps.db.Db
import dev.bballmaps.espn.EspnClient
import dev.bballmaps.ingest.Ingest
import graphql.analysis.MaxQueryComplexityInstrumentation
import graphql.analysis.MaxQueryDepthInstrumentation
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.bodylimit.RequestBodyLimit
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.system.exitProcess

/**
 * Usage:
 *   serve                      start the GraphQL API (default), with the 30-minute ingest loop
 *   ingest teams               teams and conferences
 *   ingest rosters             all 30 rosters
 *   ingest dates FROM [TO]     scoreboards for a date range (yyyy-mm-dd), then any new final games
 *   ingest season              from the season's opening night to today
 *   ingest reprocess           re-parse archived summaries into shots
 *   ingest schedule [DAYS]     upcoming games for the next DAYS (default 14)
 *   accounts list              every account link and its status
 *   accounts approve EMAIL     approve the pending link of EMAIL
 */
fun main(args: Array<String>) {
    val command = args.firstOrNull() ?: "serve"
    if (command == "serve") {
        val problems = Config.productionProblems()
        if (problems.isNotEmpty()) {
            System.err.println("Not starting in production:\n" + problems.joinToString("\n") { "  - $it" })
            exitProcess(1)
        }
    }
    Db.dataSource // runs migrations
    when (command) {
        "serve" -> serve()
        "ingest" -> runBlocking { ingest(args.drop(1)) }
        "accounts" -> accounts(args.drop(1))
        else -> error("unknown command: ${args.joinToString(" ")}")
    }
}

private suspend fun ingest(args: List<String>) {
    val espn = EspnClient(Config.espnRps)
    val ingest = Ingest(espn)
    val today = LocalDate.now(Config.eastern)
    when (args.firstOrNull()) {
        "teams" -> ingest.syncTeams()
        "rosters" -> ingest.syncRosters()
        "dates" -> {
            val from = LocalDate.parse(args[1])
            val to = args.getOrNull(2)?.let(LocalDate::parse) ?: from
            ingest.syncDates(from, to)
        }
        "season" -> {
            ingest.syncTeams()
            ingest.syncRosters()
            // opening night is in the third or fourth week of October
            ingest.syncDates(LocalDate.of(Config.currentSeason() - 1, 10, 15), today)
            ingest.syncSchedule(today.plusDays(1), 14)
        }
        "schedule" -> ingest.syncSchedule(today, args.getOrNull(1)?.toInt() ?: 14)
        "reprocess" -> println("reprocessed ${ingest.reprocessArchive()} games")
        else -> error("ingest teams|rosters|dates FROM [TO]|season|reprocess|schedule [DAYS]")
    }
    espn.close()
}

private fun accounts(args: List<String>) {
    when (args.firstOrNull()) {
        "list" -> Accounts.allLinks().forEach {
            println("${it.id.value}\t${it.status}\t${it.role}\t${it.team()?.abbreviation}\t${it.displayName}\t${it.email}")
        }
        "approve" -> {
            val email = args.getOrNull(1) ?: error("accounts approve EMAIL")
            val link = Accounts.approveByEmail(email)
            println(link?.let { "approved ${it.role} ${it.displayName} for $email" } ?: "no pending link for $email")
        }
        else -> error("accounts list|approve EMAIL")
    }
}

private fun serve() {
    embeddedServer(Netty, port = Config.port, host = "0.0.0.0") { module() }.start(wait = true)
}

fun Application.module() {
    install(GraphQL) {
        schema {
            packages = listOf("dev.bballmaps.api", "dev.bballmaps.domain")
            queries = listOf(RootQuery())
            mutations = listOf(RootMutation())
        }
        engine {
            exceptionHandler = ErrorHandler()
            introspection { enabled = !Config.production }
            if (Config.production) {
                // far above what the app sends; stops one request from asking for everything at once
                instrumentations = listOf(MaxQueryDepthInstrumentation(12), MaxQueryComplexityInstrumentation(300))
            }
        }
        server {
            contextFactory = RequestContextFactory()
        }
    }
    // Resolvers block on the database, so keep them off Netty's few threads (one per CPU).
    intercept(ApplicationCallPipeline.Call) { withContext(Dispatchers.IO) { proceed() } }
    install(RequestBodyLimit) { bodyLimit { 256 * 1024L } }
    routing {
        graphQLPostRoute()
        graphQLGetRoute()
        if (!Config.production) {
            graphQLSDLRoute()
            graphiQLRoute()
        }
        // /health: the process is up. /ready: it can also reach the database.
        get("/health") { call.respondText("ok") }
        get("/ready") {
            val ready = runCatching { Db.use { it.isValid(2) } }.getOrDefault(false)
            if (ready) call.respondText("ok") else call.respondText("database unreachable", status = HttpStatusCode.ServiceUnavailable)
        }
    }
    if (Config.scheduleIngest) Ingest(EspnClient(Config.espnRps)).schedule(this)
}
