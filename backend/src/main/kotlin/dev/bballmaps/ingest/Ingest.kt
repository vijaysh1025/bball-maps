package dev.bballmaps.ingest

import dev.bballmaps.Config
import dev.bballmaps.db.Db
import dev.bballmaps.db.exec
import dev.bballmaps.db.query
import dev.bballmaps.espn.EspnClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.io.File
import java.io.IOException
import java.sql.Connection
import java.time.LocalDate
import java.util.zip.GZIPOutputStream

/**
 * Pulls ESPN data into Postgres. Finished games are fetched once and kept: the only
 * repeated calls are the scoreboard for recent dates, rosters and teams.
 */
class Ingest(private val espn: EspnClient) {
    private val log = LoggerFactory.getLogger(Ingest::class.java)

    suspend fun syncTeams() {
        val teams = Normalizer.teams(espn.teams())
        val conferences = runCatching { Normalizer.conferences(espn.standings()) }.getOrElse { emptyMap() }
        Db.tx { c -> teams.forEach { upsertTeam(c, it, conferences[it.id]) } }
        log.info("teams: ${teams.size} upserted")
    }

    suspend fun syncRosters() {
        val teamIds = Db.use { c -> c.query("select id from teams") { it.getString(1) } }
        var count = 0
        for (id in teamIds) {
            val json = espn.roster(id)
            val players = Normalizer.roster(json, id)
            val coaches = Normalizer.coaches(json, id)
            // roster is authoritative for a player's current team
            Db.tx { c ->
                players.forEach { upsertPlayer(c, it, overwriteTeam = true) }
                coaches.forEach { upsertCoach(c, it) }
            }
            count += players.size
        }
        log.info("rosters: $count players across ${teamIds.size} teams")
    }

    /** Upserts games for each date and ingests any final game not yet ingested. */
    suspend fun syncDates(from: LocalDate, to: LocalDate) {
        ensureTeams()
        val known = Db.use { c -> c.query("select id from teams") { it.getString(1) }.toSet() }
        var date = from
        while (!date.isAfter(to)) {
            // skip exhibition games against non-NBA teams
            val games = Normalizer.scoreboardGames(espn.scoreboard(date))
                .filter { it.homeTeamId in known && it.awayTeamId in known }
            Db.tx { c -> games.forEach { upsertGame(c, it) } }
            date = date.plusDays(1)
        }
        ingestPendingGames()
    }

    /** Upcoming games for the next [days] days, so the app can show each team's next game. */
    suspend fun syncSchedule(from: LocalDate, days: Int) {
        ensureTeams()
        val known = Db.use { c -> c.query("select id from teams") { it.getString(1) }.toSet() }
        var n = 0
        for (i in 0 until days) {
            val games = Normalizer.scoreboardGames(espn.scoreboard(from.plusDays(i.toLong())))
                .filter { it.homeTeamId in known && it.awayTeamId in known }
            Db.tx { c -> games.forEach { upsertGame(c, it) } }
            n += games.size
        }
        log.info("schedule: $n games over $days days from $from")
    }

    suspend fun ingestPendingGames() {
        val pending = Db.use { c ->
            c.query(
                "select id from games where status = 'STATUS_FINAL' and ingested_at is null order by start_time",
            ) { it.getString(1) }
        }
        log.info("games to ingest: ${pending.size}")
        pending.forEachIndexed { i, id ->
            runCatching { ingestGame(id) }
                .onSuccess { n -> log.info("[${i + 1}/${pending.size}] game $id: $n shots") }
                .onFailure { e -> log.warn("game $id failed: ${e.message}") }
        }
    }

    suspend fun ingestGame(eventId: String): Int {
        val text = espn.summaryText(eventId)
        archive("summary", eventId, text)
        val detail = Normalizer.summary(eventId, espn.parse(text)) ?: error("unparseable summary")
        Db.tx { c ->
            upsertGame(c, detail.game)
            detail.players.forEach { upsertPlayer(c, it, overwriteTeam = false) }
            detail.shots.forEach { insertShot(c, it) }
            detail.plays.forEach { insertPlay(c, it) }
            detail.appearances.forEach { insertAppearance(c, it) }
            c.exec("update games set ingested_at = now() where id = ?", listOf(eventId))
        }
        return detail.shots.size
    }

    /** Re-parse every archived summary, e.g. after changing zones or the coordinate offset, or to fill plays. */
    fun reprocessArchive(): Int {
        val dir = File(Config.rawDir, "summary")
        val files = dir.listFiles { f -> f.name.endsWith(".json.gz") }.orEmpty()
        for (f in files) {
            val id = f.name.removeSuffix(".json.gz")
            val text = java.util.zip.GZIPInputStream(f.inputStream()).bufferedReader().readText()
            val detail = Normalizer.summary(id, espn.parse(text)) ?: continue
            Db.tx { c ->
                c.exec("delete from shots where game_id = ?", listOf(id))
                c.exec("delete from plays where game_id = ?", listOf(id))
                c.exec("delete from game_players where game_id = ?", listOf(id))
                detail.players.forEach { upsertPlayer(c, it, overwriteTeam = false) }
                detail.shots.forEach { insertShot(c, it) }
                detail.plays.forEach { insertPlay(c, it) }
                detail.appearances.forEach { insertAppearance(c, it) }
            }
        }
        return files.size
    }

    /**
     * Polls recent dates every 30 minutes so finished games appear without a manual run, refreshes the
     * next two weeks' schedule every 6 hours, and rosters once a day so trades and signings show up.
     */
    fun schedule(scope: CoroutineScope) = scope.launch {
        var lastSchedule = 0L
        var lastRosters = 0L
        while (isActive) {
            runCatching {
                val today = LocalDate.now(Config.eastern)
                syncDates(today.minusDays(1), today)
                if (System.currentTimeMillis() - lastSchedule > 6 * 3600_000L) {
                    syncSchedule(today.plusDays(1), 14)
                    lastSchedule = System.currentTimeMillis()
                }
                if (System.currentTimeMillis() - lastRosters > 24 * 3600_000L) {
                    syncRosters()
                    lastRosters = System.currentTimeMillis()
                }
            }.onFailure { log.warn("scheduled ingest failed: ${it.message}") }
            delay(30 * 60 * 1000L)
        }
    }

    private suspend fun ensureTeams() {
        val n = Db.use { c -> c.query("select count(*) from teams") { it.getInt(1) }.first() }
        if (n == 0) syncTeams()
    }

    private fun archive(kind: String, id: String, text: String) {
        val file = File(Config.rawDir, "$kind/$id.json.gz")
        try {
            file.parentFile.mkdirs()
            GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(text) }
        } catch (e: IOException) {
            // The game still goes into the database; only `ingest reprocess` will miss it.
            log.warn("could not archive $kind $id in ${Config.rawDir}: ${e.message}")
        }
    }

    private fun upsertTeam(c: Connection, t: TeamRow, conference: String?) = c.exec(
        """
        insert into teams (id, abbreviation, display_name, short_name, location, color, alt_color, logo_url, conference)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
        on conflict (id) do update set abbreviation = excluded.abbreviation, display_name = excluded.display_name,
          short_name = excluded.short_name, location = excluded.location, color = excluded.color,
          alt_color = excluded.alt_color, logo_url = excluded.logo_url,
          conference = coalesce(excluded.conference, teams.conference), updated_at = now()
        """.trimIndent(),
        listOf(t.id, t.abbreviation, t.displayName, t.shortName, t.location, t.color, t.altColor, t.logoUrl, conference),
    )

    private fun upsertPlayer(c: Connection, p: PlayerRow, overwriteTeam: Boolean) = c.exec(
        """
        insert into players (id, full_name, position, jersey, headshot_url, team_id)
        values (?, ?, ?, ?, ?, (select id from teams where id = ?))
        on conflict (id) do update set full_name = excluded.full_name,
          position = coalesce(excluded.position, players.position),
          jersey = coalesce(excluded.jersey, players.jersey),
          headshot_url = coalesce(excluded.headshot_url, players.headshot_url),
          team_id = ${if (overwriteTeam) "excluded.team_id" else "coalesce(players.team_id, excluded.team_id)"},
          updated_at = now()
        """.trimIndent(),
        listOf(p.id, p.fullName, p.position, p.jersey, p.headshotUrl, p.teamId),
    )

    private fun upsertCoach(c: Connection, r: CoachRow) = c.exec(
        """
        insert into coaches (id, full_name, team_id) values (?, ?, ?)
        on conflict (id) do update set full_name = excluded.full_name, team_id = excluded.team_id, updated_at = now()
        """.trimIndent(),
        listOf(r.id, r.fullName, r.teamId),
    )

    private fun upsertGame(c: Connection, g: GameRow) = c.exec(
        """
        insert into games (id, start_time, game_date, season, season_type, status, home_team_id, away_team_id, home_score, away_score)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        on conflict (id) do update set start_time = excluded.start_time, game_date = excluded.game_date,
          season = excluded.season, season_type = excluded.season_type, status = excluded.status,
          home_score = coalesce(excluded.home_score, games.home_score),
          away_score = coalesce(excluded.away_score, games.away_score)
        """.trimIndent(),
        listOf(g.id, g.startTime, g.gameDate, g.season, g.seasonType, g.status, g.homeTeamId, g.awayTeamId, g.homeScore, g.awayScore),
    )

    private fun insertShot(c: Connection, s: ShotRow) = c.exec(
        """
        insert into shots (id, game_id, season, season_type, game_date, team_id, opponent_id, is_home, shooter_id,
          assister_id, period, clock, x, y, distance_ft, made, points_attempted, points, shot_type, zone)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        on conflict (id) do nothing
        """.trimIndent(),
        listOf(s.id, s.gameId, s.season, s.seasonType, s.gameDate, s.teamId, s.opponentId, s.isHome, s.shooterId,
            s.assisterId, s.period, s.clock, s.x.toFloat(), s.y.toFloat(), s.distanceFt, s.made, s.pointsAttempted,
            s.points, s.shotType, s.zone),
    )

    private fun insertAppearance(c: Connection, a: AppearanceRow) = c.exec(
        """
        insert into game_players (game_id, player_id, team_id, starter, minutes) values (?, ?, ?, ?, ?)
        on conflict (game_id, player_id) do update set starter = excluded.starter, minutes = excluded.minutes
        """.trimIndent(),
        listOf(a.gameId, a.playerId, a.teamId, a.starter, a.minutes),
    )

    private fun insertPlay(c: Connection, p: PlayRow) = c.exec(
        """
        insert into plays (id, game_id, seq, period, clock, team_id, athlete_id, type, text, scoring_play,
          score_value, shooting_play, points_attempted, home_score, away_score)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        on conflict (id) do nothing
        """.trimIndent(),
        listOf(p.id, p.gameId, p.seq, p.period, p.clock, p.teamId, p.athleteId, p.type, p.text, p.scoringPlay,
            p.scoreValue, p.shootingPlay, p.pointsAttempted, p.homeScore, p.awayScore),
    )
}
