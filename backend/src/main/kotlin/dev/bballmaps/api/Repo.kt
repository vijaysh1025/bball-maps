package dev.bballmaps.api

import com.expediagroup.graphql.generator.scalars.ID
import com.github.benmanes.caffeine.cache.Caffeine
import dev.bballmaps.Config
import dev.bballmaps.db.Db
import dev.bballmaps.db.intOrNull
import dev.bballmaps.db.query
import dev.bballmaps.domain.ShotZone
import java.sql.ResultSet
import java.time.Duration

/** All reads the API does. Every resolver goes through here; nothing calls ESPN. */
object Repo {
    private val teamCache = Caffeine.newBuilder().expireAfterWrite(Duration.ofHours(24)).build<String, List<Team>>()
    private val baselineCache = Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(30)).build<String, List<ZoneSplit>>()

    private const val MAX_SHOTS = 20_000

    // An empty list is not cached: a new server starts before its first ingest.
    fun teams(): List<Team> = teamCache.getIfPresent("all")
        ?: Db.use { c -> c.query("select * from teams order by display_name") { teamOf(it) } }
            .also { if (it.isNotEmpty()) teamCache.put("all", it) }

    fun team(id: String): Team? = teams().firstOrNull { it.id.value == id }

    fun player(id: String): Player? = Db.use { c ->
        c.query("select * from players where id = ?", listOf(id)) { playerOf(it) }.firstOrNull()
    }

    fun playersByTeam(teamId: String): List<Player> = Db.use { c ->
        c.query("select * from players where team_id = ? order by full_name", listOf(teamId)) { playerOf(it) }
    }

    fun search(text: String, first: Int): SearchResults {
        val q = text.trim()
        if (q.length < 2) return SearchResults(emptyList(), emptyList())
        val ql = q.lowercase()
        val teams = teams().filter { t ->
            listOf(t.displayName, t.shortName, t.location, t.abbreviation).any { it.lowercase().contains(ql) }
        }.take(first)
        val players = Db.use { c ->
            c.query(
                """
                select *, similarity(full_name, ?) as sim from players
                where full_name ilike ? or full_name % ?
                order by (full_name ilike ?) desc, sim desc, full_name
                limit ?
                """.trimIndent(),
                listOf(q, "%$q%", q, "$q%", first),
            ) { playerOf(it) }
        }
        return SearchResults(teams, players)
    }

    fun topPlayers(season: Int, first: Int): List<PlayerVolume> = Db.use { c ->
        c.query(
            """
            select p.*, count(*) as fga, avg(case when s.made then 1.0 else 0.0 end) as fg
            from shots s join players p on p.id = s.shooter_id
            where s.season = ? and s.season_type = 2
            group by p.id order by fga desc limit ?
            """.trimIndent(),
            listOf(season, first),
        ) { PlayerVolume(playerOf(it), it.getInt("fga"), it.getDouble("fg")) }
    }

    fun seasons(): List<Int> = Db.use { c ->
        c.query("select distinct season from games order by season desc") { it.getInt(1) }
    }.ifEmpty { listOf(Config.currentSeason()) }

    fun shotChart(f: ShotFilter): ShotChart {
        val where = mutableListOf("s.season = ?")
        val params = mutableListOf<Any?>(f.season)
        f.seasonType?.let { where += "s.season_type = ?"; params.add(it.code) }
        f.playerId?.let { where += "s.shooter_id = ?"; params.add(it.value) }
        f.teamId?.let { where += "s.team_id = ?"; params.add(it.value) }
        f.opponentId?.let { where += "s.opponent_id = ?"; params.add(it.value) }
        f.periods?.takeIf { it.isNotEmpty() }?.let { where += "s.period = any(?)"; params.add(it) }
        f.homeAway?.let { where += "s.is_home = ?"; params.add(it == HomeAway.HOME) }
        f.made?.let { where += "s.made = ?"; params.add(it) }
        f.zones?.takeIf { it.isNotEmpty() }?.let { where += "s.zone = any(?)"; params.add(it.map { z -> z.name }) }
        f.gameIds?.takeIf { it.isNotEmpty() }?.let { where += "s.game_id = any(?)"; params.add(it.map { id -> id.value }) }
        f.assisted?.let { where += if (it) "s.assister_id is not null" else "s.assister_id is null" }
        f.assisterId?.let { where += "s.assister_id = ?"; params.add(it.value) }
        f.lastNGames?.takeIf { it > 0 }?.let { n ->
            where += "s.game_id = any(?)"
            params.add(lastGames(f, n))
        }

        val shots = Db.use { c ->
            c.query(
                """
                select s.*, p.full_name as shooter_name, ap.full_name as assister_name, o.abbreviation as opp
                from shots s
                left join players p on p.id = s.shooter_id
                left join players ap on ap.id = s.assister_id
                left join teams o on o.id = s.opponent_id
                where ${where.joinToString(" and ")}
                order by s.game_date desc, s.period, s.clock desc
                limit $MAX_SHOTS
                """.trimIndent(),
                params,
            ) { shotOf(it) }
        }

        val zones = ShotZone.entries.map { z ->
            val inZone = shots.filter { it.zone == z }
            split(z, inZone.size, inZone.count { it.made })
        }.filter { it.attempts > 0 }

        return ShotChart(
            shots = shots,
            zones = zones,
            totals = totals(shots),
            leagueBaseline = leagueBaseline(f.season, f.seasonType),
            games = shots.map { it.gameId }.distinct().size,
        )
    }

    fun leagueBaseline(season: Int, seasonType: SeasonType?): List<ZoneSplit> =
        baselineCache.get("$season-${seasonType?.code}") {
            Db.use { c ->
                c.query(
                    """
                    select zone, count(*) as a, sum(case when made then 1 else 0 end) as m
                    from shots where season = ? ${if (seasonType != null) "and season_type = ?" else ""}
                    group by zone
                    """.trimIndent(),
                    listOfNotNull(season, seasonType?.code),
                ) { split(ShotZone.valueOf(it.getString("zone")), it.getInt("a"), it.getInt("m")) }
            }
        }

    private fun lastGames(f: ShotFilter, n: Int): List<String> = Db.use { c ->
        val entity = when {
            f.playerId != null -> "shooter_id = ?" to f.playerId.value
            f.teamId != null -> "team_id = ?" to f.teamId.value
            else -> "true" to null
        }
        c.query(
            """
            select game_id from shots where season = ? and ${entity.first}
            group by game_id order by max(game_date) desc limit ?
            """.trimIndent(),
            listOfNotNull(f.season, entity.second, n),
        ) { it.getString(1) }
    }

    fun game(id: String): Game? = Db.use { c ->
        c.query("select * from games where id = ?", listOf(id)) { gameOf(it) }.firstOrNull()
    }

    /** Finished games with shots, newest first, for a team, a player, or the whole league. */
    fun games(season: Int, teamId: String?, playerId: String?, first: Int): List<Game> = Db.use { c ->
        val (cond, extra) = when {
            playerId != null -> "g.id in (select game_id from shots where shooter_id = ?)" to listOf(playerId)
            teamId != null -> "(g.home_team_id = ? or g.away_team_id = ?)" to listOf(teamId, teamId)
            else -> "true" to emptyList()
        }
        val params = listOf<Any?>(season) + extra + first
        c.query(
            """
            select g.* from games g
            where g.season = ? and g.ingested_at is not null and $cond
            order by g.start_time desc limit ?
            """.trimIndent(),
            params,
        ) { gameOf(it) }
    }

    fun plays(gameId: String): List<Play> = Db.use { c ->
        val shots = c.query(
            """
            select s.*, p.full_name as shooter_name, ap.full_name as assister_name, o.abbreviation as opp
            from shots s
            left join players p on p.id = s.shooter_id
            left join players ap on ap.id = s.assister_id
            left join teams o on o.id = s.opponent_id
            where s.game_id = ?
            """.trimIndent(),
            listOf(gameId),
        ) { shotOf(it) }.associateBy { it.id.value }
        c.query(
            """
            select pl.*, p.full_name as athlete_name from plays pl
            left join players p on p.id = pl.athlete_id
            where pl.game_id = ? order by pl.seq
            """.trimIndent(),
            listOf(gameId),
        ) { r ->
            val id = r.getString("id")
            Play(
                id = ID(id),
                sequence = r.getInt("seq"),
                period = r.getInt("period"),
                clock = r.getString("clock"),
                teamId = r.getString("team_id")?.let(::ID),
                athleteId = r.getString("athlete_id")?.let(::ID),
                athleteName = r.getString("athlete_name"),
                type = r.getString("type"),
                text = r.getString("text"),
                scoringPlay = r.getBoolean("scoring_play"),
                scoreValue = r.getInt("score_value"),
                shootingPlay = r.getBoolean("shooting_play"),
                pointsAttempted = r.getInt("points_attempted"),
                homeScore = r.getInt("home_score"),
                awayScore = r.getInt("away_score"),
                shot = shots[id],
            )
        }
    }

    fun gameOf(r: ResultSet) = Game(
        id = ID(r.getString("id")),
        date = r.getDate("game_date").toLocalDate().toString(),
        season = r.getInt("season"),
        seasonType = SeasonType.of(r.getInt("season_type")),
        homeScore = r.intOrNull("home_score"),
        awayScore = r.intOrNull("away_score"),
        homeTeamId = r.getString("home_team_id"),
        awayTeamId = r.getString("away_team_id"),
        startTime = r.getObject("start_time", java.time.OffsetDateTime::class.java).toInstant().toString(),
        status = r.getString("status"),
    )

    private fun totals(shots: List<Shot>): ShotTotals {
        val a = shots.size
        val m = shots.count { it.made }
        val ta = shots.count { it.pointsAttempted == 3 }
        val tm = shots.count { it.pointsAttempted == 3 && it.made }
        return ShotTotals(
            attempts = a, makes = m, fgPct = pct(m, a),
            threeAttempts = ta, threeMakes = tm, fg3Pct = pct(tm, ta),
            efgPct = if (a == 0) 0.0 else (m + 0.5 * tm) / a,
            points = shots.sumOf { it.points },
        )
    }

    private fun split(z: ShotZone, a: Int, m: Int) = ZoneSplit(z, a, m, pct(m, a))
    private fun pct(m: Int, a: Int) = if (a == 0) 0.0 else m.toDouble() / a

    private fun teamOf(r: ResultSet) = Team(
        id = ID(r.getString("id")),
        abbreviation = r.getString("abbreviation"),
        displayName = r.getString("display_name"),
        shortName = r.getString("short_name"),
        location = r.getString("location"),
        color = r.getString("color"),
        altColor = r.getString("alt_color"),
        logoUrl = r.getString("logo_url"),
        conference = r.getString("conference")?.let { Conference.valueOf(it) },
    )

    fun playerOf(r: ResultSet) = Player(
        id = ID(r.getString("id")),
        fullName = r.getString("full_name"),
        position = r.getString("position"),
        jersey = r.getString("jersey"),
        headshotUrl = r.getString("headshot_url"),
        teamId = r.getString("team_id"),
    )

    private fun shotOf(r: ResultSet) = Shot(
        id = ID(r.getString("id")),
        gameId = ID(r.getString("game_id")),
        gameDate = r.getDate("game_date").toLocalDate().toString(),
        opponent = r.getString("opp") ?: "",
        period = r.getInt("period"),
        clock = r.getString("clock"),
        x = r.getFloat("x").toDouble(),
        y = r.getFloat("y").toDouble(),
        distanceFt = r.intOrNull("distance_ft"),
        made = r.getBoolean("made"),
        pointsAttempted = r.getInt("points_attempted"),
        points = r.getInt("points"),
        shotType = r.getString("shot_type"),
        zone = ShotZone.valueOf(r.getString("zone")),
        shooterId = ID(r.getString("shooter_id")),
        shooterName = r.getString("shooter_name") ?: "",
        assisterId = r.getString("assister_id")?.let(::ID),
        assisterName = r.getString("assister_name"),
    )
}
