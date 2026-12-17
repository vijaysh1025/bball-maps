package dev.bballmaps

import java.time.LocalDate
import java.time.ZoneId

object Config {
    private fun env(name: String, default: String) = System.getenv(name)?.takeIf { it.isNotBlank() } ?: default

    val dbUrl = env("DATABASE_URL", "jdbc:postgresql://localhost:5432/bballmaps")
    val dbUser = env("DATABASE_USER", "bballmaps")
    val dbPassword = env("DATABASE_PASSWORD", "bballmaps")
    val port = env("PORT", "8080").toInt()

    /** Where raw ESPN responses are archived (gzip). Stands in for object storage locally. */
    val rawDir = env("RAW_DIR", "data/raw")

    /** Requests per second to ESPN. Keep it low: the API is unofficial. */
    val espnRps = env("ESPN_RPS", "3").toDouble()

    /** Run the 30-minute ingest loop inside the API process. */
    val scheduleIngest = env("INGEST_SCHEDULE", "true").toBoolean()

    /** Emails that may approve coach links (comma-separated). Their own coach links are approved at once. */
    val adminEmails: Set<String> = env("ADMIN_EMAILS", "").split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

    /**
     * No email is sent yet: sign-in codes are printed to the log, and with this on (the local default)
     * also returned by `requestLoginCode` so the app can show them. Turn off once email sending exists.
     */
    val devLoginCodes = env("DEV_LOGIN_CODES", "true").toBoolean()

    val eastern: ZoneId = ZoneId.of("America/New_York")

    /** ESPN season year: the 2026-27 season is 2027. The NBA season starts in October. */
    fun currentSeason(today: LocalDate = LocalDate.now(eastern)): Int =
        if (today.monthValue >= 10) today.year + 1 else today.year
}
