package dev.bballmaps.espn

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class EspnException(message: String) : RuntimeException(message)

/**
 * The only class that talks to ESPN. One shared instance, throttled to [rps] requests a
 * second, retrying 429 and 5xx with exponential backoff.
 */
class EspnClient(rps: Double) {
    private val log = LoggerFactory.getLogger(EspnClient::class.java)
    private val http = HttpClient(CIO) {
        expectSuccess = false
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val gate = Mutex()
    private val minGapMs = (1000.0 / rps).toLong()
    private var lastRequestAt = 0L

    private suspend fun throttle() = gate.withLock {
        val wait = lastRequestAt + minGapMs - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastRequestAt = System.currentTimeMillis()
    }

    /** Returns the raw body so callers can archive exactly what ESPN sent. */
    suspend fun getText(url: String): String {
        var backoff = 1_000L
        repeat(4) { attempt ->
            throttle()
            val res = runCatching { http.get(url) { header("Accept", "application/json") } }
            val r = res.getOrNull()
            when {
                r != null && r.status.isSuccess() -> return r.bodyAsText()
                r != null && r.status.value != 429 && r.status.value < 500 ->
                    throw EspnException("ESPN ${r.status.value} for $url")
                else -> {
                    log.warn("ESPN attempt ${attempt + 1} failed for $url: ${r?.status ?: res.exceptionOrNull()}")
                    delay(backoff)
                    backoff *= 2
                }
            }
        }
        throw EspnException("ESPN gave up after retries: $url")
    }

    fun parse(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    suspend fun teams() = parse(getText("$SITE/teams"))
    suspend fun standings() = parse(getText("https://site.api.espn.com/apis/v2/sports/basketball/nba/standings"))
    suspend fun roster(teamId: String) = parse(getText("$SITE/teams/$teamId/roster"))
    suspend fun scoreboard(date: LocalDate) = parse(getText("$SITE/scoreboard?dates=${date.format(YMD)}&limit=50"))
    suspend fun summaryText(eventId: String) = getText("$SITE/summary?event=$eventId")

    fun close() = http.close()

    companion object {
        const val SITE = "https://site.api.espn.com/apis/site/v2/sports/basketball/nba"
        private val YMD = DateTimeFormatter.ofPattern("yyyyMMdd")
    }
}
