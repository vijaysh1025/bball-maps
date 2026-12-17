package dev.bballmaps

import com.expediagroup.graphql.server.ktor.GraphQL
import com.expediagroup.graphql.server.ktor.graphQLGetRoute
import com.expediagroup.graphql.server.ktor.graphQLPostRoute
import com.expediagroup.graphql.server.ktor.graphQLSDLRoute
import com.expediagroup.graphql.server.ktor.graphiQLRoute
import dev.bballmaps.api.Accounts
import dev.bballmaps.api.RequestContextFactory
import dev.bballmaps.api.RootMutation
import dev.bballmaps.api.RootQuery
import dev.bballmaps.db.Db
import dev.bballmaps.espn.EspnClient
import dev.bballmaps.ingest.Ingest
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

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
    Db.dataSource // runs migrations
    when (args.firstOrNull() ?: "serve") {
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
        server {
            contextFactory = RequestContextFactory()
        }
    }
    routing {
        graphQLPostRoute()
        graphQLGetRoute()
        graphQLSDLRoute()
        graphiQLRoute()
        get("/health") { call.respondText("ok") }
    }
    if (Config.scheduleIngest) Ingest(EspnClient(Config.espnRps)).schedule(this)
}
