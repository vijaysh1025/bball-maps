package dev.bballmaps.api

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.expediagroup.graphql.generator.scalars.ID
import dev.bballmaps.auth.Principal
import dev.bballmaps.auth.UserError
import dev.bballmaps.db.Db
import dev.bballmaps.db.exec
import dev.bballmaps.db.query
import java.sql.Connection
import java.sql.ResultSet
import java.time.OffsetDateTime

enum class Position { PG, SG, SF, PF, C }

enum class PlanStatus { DRAFT, SUBMITTED }

@GraphQLDescription("One of our players in a plan: their position and the opponents they defend")
data class AssignmentInput(
    val playerId: ID,
    val position: Position? = null,
    val primaryOpponentId: ID? = null,
    val secondaryOpponentId: ID? = null,
)

data class Assignment(
    val position: Position?,
    @GraphQLIgnore val playerId: String,
    @GraphQLIgnore val primaryOpponentId: String?,
    @GraphQLIgnore val secondaryOpponentId: String?,
) {
    fun player(): Player? = Repo.player(playerId)
    fun primaryOpponent(): Player? = primaryOpponentId?.let { Repo.player(it) }
    fun secondaryOpponent(): Player? = secondaryOpponentId?.let { Repo.player(it) }
}

@GraphQLDescription("Whether an assigned player has opened the submitted plan")
data class PlanViewer(
    val player: Player,
    @GraphQLDescription("False when no approved account is linked to this player")
    val hasAccount: Boolean,
    val firstViewedAt: String?,
    val lastViewedAt: String?,
    val viewCount: Int,
    @GraphQLDescription("Opened since the plan was last submitted")
    val seenLatest: Boolean,
)

@GraphQLDescription("A coach's plan for one game: who plays which position and whom they defend")
data class GamePlan(
    val id: ID,
    val status: PlanStatus,
    val submittedAt: String?,
    val updatedAt: String,
    val assignments: List<Assignment>,
    @GraphQLDescription("The signed-in player's own assignment; null for coaches")
    val myAssignment: Assignment?,
    @GraphQLDescription("Who has opened the plan; only for the coach, null for players")
    val viewers: List<PlanViewer>?,
    @GraphQLIgnore val teamId: String,
    @GraphQLIgnore val opponentId: String,
    @GraphQLIgnore val gameId: String,
) {
    fun game(): Game? = Repo.game(gameId)
    fun team(): Team? = Repo.team(teamId)
    fun opponent(): Team? = Repo.team(opponentId)
}

@GraphQLDescription("How a player has been used lately: starts, minutes and shots over the team's last games")
data class RotationPlayer(
    val player: Player,
    @GraphQLDescription("Games played in the window")
    val games: Int,
    val starts: Int,
    @GraphQLDescription("Average minutes in the games played; null without box scores (run `ingest reprocess`)")
    val minutesPerGame: Double?,
    val shotsPerGame: Double,
    @GraphQLDescription("Started at least half the games played; without box scores, the 5 highest-volume shooters")
    val isStarter: Boolean,
)

/** Game plans: coaches write their team's, players read submitted ones and are counted as viewers. */
object Plans {
    private data class Row(val id: Long, val status: PlanStatus, val submittedAt: OffsetDateTime?, val updatedAt: OffsetDateTime)

    /** Games of [teamId] that have not finished, soonest first. */
    fun upcomingGames(teamId: String, first: Int): List<Game> = Db.use { c ->
        c.query(
            """
            select * from games
            where (home_team_id = ? or away_team_id = ?) and status <> 'STATUS_FINAL'
              and start_time > now() - interval '4 hours'
            order by start_time limit ?
            """.trimIndent(),
            listOf(teamId, teamId, first),
        ) { Repo.gameOf(it) }
    }

    /**
     * The current roster of [teamId], most-used first: by starts, then minutes, then shots, over the
     * team's last [lastN] ingested games. Falls back to shot volume where box scores are missing.
     */
    fun rotation(teamId: String, lastN: Int): List<RotationPlayer> = Db.use { c ->
        val recent = c.query(
            """
            select id from games where (home_team_id = ? or away_team_id = ?) and ingested_at is not null
            order by start_time desc limit ?
            """.trimIndent(),
            listOf(teamId, teamId, lastN),
        ) { it.getString(1) }
        data class Use(val games: Int, val starts: Int, val minutes: Double?, val shots: Int)
        val usage = c.query(
            """
            select p.id,
              (select count(*) from game_players g where g.player_id = p.id and g.game_id = any(?)) as games,
              (select count(*) from game_players g where g.player_id = p.id and g.game_id = any(?) and g.starter) as starts,
              (select avg(g.minutes) from game_players g where g.player_id = p.id and g.game_id = any(?)) as minutes,
              (select count(*) from shots s where s.shooter_id = p.id and s.game_id = any(?)) as shots,
              (select count(distinct s.game_id) from shots s where s.shooter_id = p.id and s.game_id = any(?)) as shot_games
            from players p where p.team_id = ?
            """.trimIndent(),
            listOf(recent, recent, recent, recent, recent, teamId),
        ) { r ->
            val games = r.getInt("games").takeIf { it > 0 } ?: r.getInt("shot_games")
            r.getString("id") to Use(games, r.getInt("starts"), r.getObject("minutes")?.let { r.getDouble("minutes") }, r.getInt("shots"))
        }.toMap()
        val haveBoxScores = usage.values.any { it.starts > 0 }
        // A regular starter starts at least half the games they play, over at least two games when there are
        // two to count. Ranking by that rate, not by total starts, keeps a starter who missed games with the
        // starters (four starts in four games beats five in eight).
        val minGames = minOf(2, recent.size)
        fun Use.regular() = games >= minGames && games > 0 && starts * 2 >= games
        fun Use.rate() = if (games == 0) 0.0 else starts.toDouble() / games
        val ranked = Repo.playersByTeam(teamId)
            .map { it to (usage[it.id.value] ?: Use(0, 0, null, 0)) }
            .sortedWith(compareByDescending<Pair<Player, Use>> { it.second.regular() }
                .thenByDescending { it.second.rate() }
                .thenByDescending { it.second.minutes ?: 0.0 }
                .thenByDescending { it.second.shots }
                .thenBy { it.first.fullName })
        ranked.mapIndexed { i, (player, u) ->
            RotationPlayer(
                player = player,
                games = u.games,
                starts = u.starts,
                minutesPerGame = u.minutes,
                shotsPerGame = if (u.games == 0) 0.0 else u.shots.toDouble() / u.games,
                isStarter = if (haveBoxScores) u.regular() && i < 5 else i < 5 && u.shots > 0,
            )
        }
    }

    fun coachPlan(p: Principal, gameId: String): GamePlan? {
        val link = Accounts.requireCoach(p)
        val opponent = opponentOf(gameId, link.teamId)
        return Db.use { c ->
            val row = planRow(c, link.teamId, gameId) ?: return@use null
            toPlan(c, row, link.teamId, opponent, gameId, mine = null, viewers = viewers(c, row))
        }
    }

    /** Replaces the plan's assignments. Creates a draft on first save; a submitted plan stays submitted. */
    fun save(p: Principal, gameId: String, inputs: List<AssignmentInput>): GamePlan {
        val link = Accounts.requireCoach(p)
        val opponent = opponentOf(gameId, link.teamId)
        val ours = Repo.playersByTeam(link.teamId).map { it.id.value }.toSet()
        val theirs = Repo.playersByTeam(opponent).map { it.id.value }.toSet()
        val seen = HashSet<String>()
        for (a in inputs) {
            val name = Repo.player(a.playerId.value)?.fullName ?: a.playerId.value
            if (a.playerId.value !in ours) throw UserError("$name is not on your roster")
            if (!seen.add(a.playerId.value)) throw UserError("$name is listed twice")
            listOfNotNull(a.primaryOpponentId, a.secondaryOpponentId).forEach {
                if (it.value !in theirs) throw UserError("The opponent picked for $name is not on their roster")
            }
            if (a.primaryOpponentId != null && a.primaryOpponentId == a.secondaryOpponentId) {
                throw UserError("$name has the same primary and secondary matchup")
            }
        }
        return Db.tx { c ->
            val planId = c.query(
                """
                insert into game_plans (team_id, game_id, status, created_by) values (?, ?, 'DRAFT', ?)
                on conflict (team_id, game_id) do update set updated_at = now()
                returning id
                """.trimIndent(),
                listOf(link.teamId, gameId, p.userId),
            ) { it.getLong(1) }.first()
            c.exec("delete from plan_assignments where plan_id = ?", listOf(planId))
            for (a in inputs) {
                c.exec(
                    """
                    insert into plan_assignments (plan_id, player_id, position, primary_opponent_id, secondary_opponent_id)
                    values (?, ?, ?, ?, ?)
                    """.trimIndent(),
                    listOf(planId, a.playerId.value, a.position?.name, a.primaryOpponentId?.value, a.secondaryOpponentId?.value),
                )
            }
            val row = planRow(c, link.teamId, gameId)!!
            toPlan(c, row, link.teamId, opponent, gameId, mine = null, viewers = viewers(c, row))
        }
    }

    /** Publishes the plan to the team's players. Submitting again marks it as updated for the monitor. */
    fun submit(p: Principal, gameId: String): GamePlan {
        val link = Accounts.requireCoach(p)
        val opponent = opponentOf(gameId, link.teamId)
        return Db.tx { c ->
            val row = planRow(c, link.teamId, gameId) ?: throw UserError("Save assignments before submitting")
            val n = c.query("select count(*) from plan_assignments where plan_id = ?", listOf(row.id)) { it.getInt(1) }.first()
            if (n == 0) throw UserError("Assign at least one player before submitting")
            c.exec(
                "update game_plans set status = 'SUBMITTED', submitted_at = now(), updated_at = now() where id = ?",
                listOf(row.id),
            )
            val updated = planRow(c, link.teamId, gameId)!!
            toPlan(c, updated, link.teamId, opponent, gameId, mine = null, viewers = viewers(c, updated))
        }
    }

    /** The submitted plan for the signed-in player's team, or null if the coach has not submitted one. */
    fun playerPlan(p: Principal, gameId: String): GamePlan? {
        val link = Accounts.requirePlayer(p)
        val opponent = opponentOf(gameId, link.teamId)
        return Db.use { c ->
            val row = planRow(c, link.teamId, gameId)?.takeIf { it.status == PlanStatus.SUBMITTED } ?: return@use null
            toPlan(c, row, link.teamId, opponent, gameId, mine = link.personId, viewers = null)
        }
    }

    /** Records that the signed-in player opened the plan. False when there is no submitted plan. */
    fun markViewed(p: Principal, gameId: String): Boolean {
        val link = Accounts.requirePlayer(p)
        return Db.use { c ->
            val row = planRow(c, link.teamId, gameId)?.takeIf { it.status == PlanStatus.SUBMITTED } ?: return@use false
            c.exec(
                """
                insert into plan_views (plan_id, user_id) values (?, ?)
                on conflict (plan_id, user_id) do update set last_viewed_at = now(), view_count = plan_views.view_count + 1
                """.trimIndent(),
                listOf(row.id, p.userId),
            )
            true
        }
    }

    /** The other team in [gameId]; fails if [teamId] is not playing in it. */
    private fun opponentOf(gameId: String, teamId: String): String {
        val g = Repo.game(gameId) ?: throw UserError("Unknown game")
        return when (teamId) {
            g.homeTeamId -> g.awayTeamId
            g.awayTeamId -> g.homeTeamId
            else -> throw UserError("Your team is not playing in this game")
        }
    }

    private fun planRow(c: Connection, teamId: String, gameId: String): Row? = c.query(
        "select id, status, submitted_at, updated_at from game_plans where team_id = ? and game_id = ?",
        listOf(teamId, gameId),
    ) {
        Row(
            it.getLong("id"), PlanStatus.valueOf(it.getString("status")),
            it.getObject("submitted_at", OffsetDateTime::class.java), it.getObject("updated_at", OffsetDateTime::class.java),
        )
    }.firstOrNull()

    private fun toPlan(
        c: Connection, row: Row, teamId: String, opponentId: String, gameId: String,
        mine: String?, viewers: List<PlanViewer>?,
    ): GamePlan {
        val assignments = c.query(
            """
            select a.* from plan_assignments a join players p on p.id = a.player_id
            where a.plan_id = ?
            order by array_position(array['PG','SG','SF','PF','C'], a.position) nulls last, p.full_name
            """.trimIndent(),
            listOf(row.id),
        ) { assignmentOf(it) }
        return GamePlan(
            id = ID(row.id.toString()),
            status = row.status,
            submittedAt = row.submittedAt?.toInstant()?.toString(),
            updatedAt = row.updatedAt.toInstant().toString(),
            assignments = assignments,
            myAssignment = mine?.let { id -> assignments.firstOrNull { it.playerId == id } },
            viewers = viewers,
            teamId = teamId,
            opponentId = opponentId,
            gameId = gameId,
        )
    }

    private fun viewers(c: Connection, row: Row): List<PlanViewer> = c.query(
        """
        select p.*, l.user_id, v.first_viewed_at, v.last_viewed_at, coalesce(v.view_count, 0) as view_count
        from plan_assignments a
        join players p on p.id = a.player_id
        left join account_links l on l.role = 'PLAYER' and l.person_id = a.player_id and l.status = 'APPROVED'
        left join plan_views v on v.plan_id = a.plan_id and v.user_id = l.user_id
        where a.plan_id = ?
        order by v.last_viewed_at desc nulls last, p.full_name
        """.trimIndent(),
        listOf(row.id),
    ) { r ->
        val last = r.getObject("last_viewed_at", OffsetDateTime::class.java)
        PlanViewer(
            player = Repo.playerOf(r),
            hasAccount = r.getObject("user_id") != null,
            firstViewedAt = r.getObject("first_viewed_at", OffsetDateTime::class.java)?.toInstant()?.toString(),
            lastViewedAt = last?.toInstant()?.toString(),
            viewCount = r.getInt("view_count"),
            seenLatest = last != null && row.status == PlanStatus.SUBMITTED && row.submittedAt != null && !last.isBefore(row.submittedAt),
        )
    }

    private fun assignmentOf(r: ResultSet) = Assignment(
        position = r.getString("position")?.let { Position.valueOf(it) },
        playerId = r.getString("player_id"),
        primaryOpponentId = r.getString("primary_opponent_id"),
        secondaryOpponentId = r.getString("secondary_opponent_id"),
    )
}
