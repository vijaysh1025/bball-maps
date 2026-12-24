package dev.bballmaps

import java.net.URI
import java.net.URLDecoder
import java.time.LocalDate
import java.time.ZoneId

object Config {
    private fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }
    private fun env(name: String, default: String) = env(name) ?: default

    /** APP_ENV=production (set in the container image) turns on the checks and defaults a public server needs. */
    val production = env("APP_ENV", "development") == "production"

    /** DATABASE_URL may be a JDBC URL, or the postgres://user:password@host/db form most hosts hand out. */
    val db: DbSettings = dbSettings(
        url = env("DATABASE_URL", "jdbc:postgresql://localhost:5432/bballmaps"),
        user = env("DATABASE_USER"),
        password = env("DATABASE_PASSWORD"),
    )
    val dbPoolSize = env("DATABASE_POOL_SIZE", "10").toInt()
    val port = env("PORT", "8080").toInt()

    /** Reverse proxies in front of the server. Decides which X-Forwarded-For entry is the real caller. */
    val trustedProxies = env("TRUSTED_PROXIES", if (production) "1" else "0").toInt()

    /** Where raw ESPN responses are archived (gzip). Only `ingest reprocess` reads it back. */
    val rawDir = env("RAW_DIR", "data/raw")

    /** Requests per second to ESPN. Keep it low: the API is unofficial. */
    val espnRps = env("ESPN_RPS", "3").toDouble()

    /** Run the 30-minute ingest loop inside the API process. */
    val scheduleIngest = env("INGEST_SCHEDULE", "true").toBoolean()

    /** Emails that may approve coach links (comma-separated). Their own coach links are approved at once. */
    val adminEmails: Set<String> = env("ADMIN_EMAILS", "").split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

    /**
     * Returns sign-in codes from `requestLoginCode` so the app can show them. That lets anyone sign in as
     * anyone, so it is on by default only for local development and refused in production.
     */
    val devLoginCodes = env("DEV_LOGIN_CODES", (!production).toString()).toBoolean()

    /** How sign-in codes are emailed; null (codes go to the log) without SMTP_HOST. */
    val smtp: SmtpSettings? = env("SMTP_HOST")?.let { host ->
        SmtpSettings(
            host = host,
            port = env("SMTP_PORT", "587").toInt(),
            user = env("SMTP_USER"),
            password = env("SMTP_PASSWORD"),
            from = env("MAIL_FROM", ""),
            tls = env("SMTP_TLS", "true").toBoolean(),
        )
    }

    /** Questions to Claude one user may ask per hour, since each one costs money. */
    val askPerHour = env("ASK_LIMIT_PER_HOUR", "60").toInt()

    val eastern: ZoneId = ZoneId.of("America/New_York")

    /** ESPN season year: the 2026-27 season is 2027. The NBA season starts in October. */
    fun currentSeason(today: LocalDate = LocalDate.now(eastern)): Int =
        if (today.monthValue >= 10) today.year + 1 else today.year

    /** What stops the API from being safe to serve in production; empty when it is fine to start. */
    fun productionProblems(): List<String> = if (!production) emptyList() else productionProblems(
        databaseUrlSet = env("DATABASE_URL") != null,
        devLoginCodes = devLoginCodes,
        smtp = smtp,
    )

    fun productionProblems(databaseUrlSet: Boolean, devLoginCodes: Boolean, smtp: SmtpSettings?): List<String> = buildList {
        if (!databaseUrlSet) add("DATABASE_URL is not set")
        if (devLoginCodes) add("DEV_LOGIN_CODES=true would let anyone sign in as anyone; remove it")
        if (smtp == null) add("SMTP_HOST is not set, so sign-in codes cannot be emailed")
        else if (smtp.from.isBlank()) add("MAIL_FROM is not set (the address sign-in codes come from)")
    }
}

data class SmtpSettings(
    val host: String,
    val port: Int,
    val user: String?,
    val password: String?,
    val from: String,
    /** Off only for a local mail catcher. */
    val tls: Boolean,
) {
    // keeps the password out of logs
    override fun toString() = "SmtpSettings($host:$port)"
}

data class DbSettings(val jdbcUrl: String, val user: String, val password: String) {
    override fun toString() = "DbSettings($user)"
}

/** An explicit [user] or [password] wins over the one in a postgres:// URL. */
fun dbSettings(url: String, user: String?, password: String?): DbSettings {
    val default = "bballmaps"
    if (!url.startsWith("postgres://") && !url.startsWith("postgresql://")) {
        return DbSettings(url, user ?: default, password ?: default)
    }
    val uri = URI(url)
    // '+' is a literal plus in this part of a URL, but URLDecoder would read it as a space
    val credentials = uri.rawUserInfo.orEmpty().split(':', limit = 2)
        .map { URLDecoder.decode(it.replace("+", "%2B"), Charsets.UTF_8) }
    val port = if (uri.port == -1) "" else ":${uri.port}"
    val query = uri.rawQuery?.let { "?$it" }.orEmpty()
    return DbSettings(
        jdbcUrl = "jdbc:postgresql://${uri.host}$port${uri.rawPath}$query",
        user = user ?: credentials[0].ifEmpty { default },
        password = password ?: credentials.getOrNull(1) ?: default,
    )
}
