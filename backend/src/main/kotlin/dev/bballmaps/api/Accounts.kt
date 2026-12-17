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

enum class Role { COACH, PLAYER }

enum class LinkStatus { PENDING, APPROVED, REJECTED, REMOVED }

@GraphQLDescription("Who a user is in real life: a coach or a player of one team. Access follows an APPROVED link.")
data class AccountLink(
    val id: ID,
    val role: Role,
    val status: LinkStatus,
    @GraphQLDescription("The coach's or player's name")
    val displayName: String,
    @GraphQLDescription("Email of the account that asked for the link")
    val email: String,
    @GraphQLDescription("When it was asked for, ISO-8601")
    val createdAt: String,
    @GraphQLIgnore val teamId: String,
    @GraphQLIgnore val personId: String?,
) {
    fun team(): Team? = Repo.team(teamId)

    @GraphQLDescription("The player, for a PLAYER link")
    fun player(): Player? = if (role == Role.PLAYER) personId?.let { Repo.player(it) } else null
}

data class Me(
    val email: String,
    @GraphQLDescription("May approve coach links")
    val isAdmin: Boolean,
    @GraphQLDescription("The pending or approved link, else the latest rejected one, else null")
    val link: AccountLink?,
)

data class Coach(val id: ID, val fullName: String, @GraphQLIgnore val teamId: String?) {
    fun team(): Team? = teamId?.let { Repo.team(it) }
}

data class LoginCodeResult(
    val sent: Boolean,
    @GraphQLDescription("The code itself, only while the server runs with DEV_LOGIN_CODES (no email is sent yet)")
    val devCode: String?,
)

data class SignInResult(
    @GraphQLDescription("Send as `Authorization: Bearer <token>`")
    val token: String,
    val me: Me,
)

/** Account links: asking to be a real coach or player, and approving those asks. */
object Accounts {
    private const val ACTIVE = "status in ('PENDING', 'APPROVED')"

    fun me(p: Principal): Me {
        val link = Db.use { c ->
            c.query(
                """
                select l.*, u.email from account_links l join users u on u.id = l.user_id
                where l.user_id = ? and l.status <> 'REMOVED'
                order by (l.status in ('PENDING', 'APPROVED')) desc, l.created_at desc limit 1
                """.trimIndent(),
                listOf(p.userId),
            ) { linkOf(it) }.firstOrNull()
        }
        return Me(p.email, p.isAdmin, link)
    }

    /** The user's approved link, if any. */
    fun approved(p: Principal): AccountLink? = Db.use { c ->
        c.query(
            "select l.*, u.email from account_links l join users u on u.id = l.user_id where l.user_id = ? and l.status = 'APPROVED'",
            listOf(p.userId),
        ) { linkOf(it) }.firstOrNull()
    }

    fun requireCoach(p: Principal): AccountLink =
        approved(p)?.takeIf { it.role == Role.COACH } ?: throw UserError("Only an approved coach can do this")

    fun requirePlayer(p: Principal): AccountLink =
        approved(p)?.takeIf { it.role == Role.PLAYER } ?: throw UserError("Only an approved player can do this")

    fun coaches(teamId: String?): List<Coach> = Db.use { c ->
        c.query(
            "select * from coaches where (?::text is null or team_id = ?) order by full_name",
            listOf(teamId, teamId),
        ) { Coach(ID(it.getString("id")), it.getString("full_name"), it.getString("team_id")) }
    }

    /**
     * Asks to be linked to a real person. A player names themselves from their team's roster. A coach
     * names a listed coach, or gives their own name as unlisted staff. Admins' coach links are approved at once.
     */
    fun request(p: Principal, role: Role, teamId: String, personId: String?, name: String?): AccountLink = Db.tx { c ->
        Repo.team(teamId) ?: throw UserError("Unknown team")
        val existing = c.query("select id from account_links where user_id = ? and $ACTIVE", listOf(p.userId)) { it.getLong(1) }
        if (existing.isNotEmpty()) throw UserError("You already have a link. Remove it before asking for another.")

        val displayName: String = when (role) {
            Role.PLAYER -> {
                val id = personId ?: throw UserError("Pick yourself from the roster")
                c.query("select full_name from players where id = ? and team_id = ?", listOf(id, teamId)) { it.getString(1) }
                    .firstOrNull() ?: throw UserError("That player is not on this team's roster")
            }
            Role.COACH -> if (personId != null) {
                c.query("select full_name from coaches where id = ? and team_id = ?", listOf(personId, teamId)) { it.getString(1) }
                    .firstOrNull() ?: throw UserError("That coach is not listed for this team")
            } else {
                name?.trim()?.takeIf { it.length >= 2 } ?: throw UserError("Enter your name")
            }
        }
        if (personId != null) {
            val taken = c.query(
                "select 1 from account_links where role = ? and person_id = ? and $ACTIVE",
                listOf(role.name, personId),
            ) { 1 }.isNotEmpty()
            if (taken) throw UserError("$displayName is already linked to another account")
        }
        val autoApprove = role == Role.COACH && p.isAdmin
        val id = c.query(
            """
            insert into account_links (user_id, role, team_id, person_id, display_name, status, decided_by, decided_at)
            values (?, ?, ?, ?, ?, ?, ?, ${if (autoApprove) "now()" else "null"}) returning id
            """.trimIndent(),
            listOf(p.userId, role.name, teamId, personId, displayName, if (autoApprove) "APPROVED" else "PENDING",
                if (autoApprove) p.userId else null),
        ) { it.getLong(1) }.first()
        byId(c, id)!!
    }

    /** Links waiting on this user: every pending link for an admin, their team's pending players for a coach. */
    fun pending(p: Principal): List<AccountLink> {
        val coachTeam = approved(p)?.takeIf { it.role == Role.COACH }?.teamId
        if (!p.isAdmin && coachTeam == null) return emptyList()
        return Db.use { c ->
            c.query(
                """
                select l.*, u.email from account_links l join users u on u.id = l.user_id
                where l.status = 'PENDING' and (? or (l.role = 'PLAYER' and l.team_id = ?))
                order by l.created_at
                """.trimIndent(),
                listOf(p.isAdmin, coachTeam),
            ) { linkOf(it) }
        }
    }

    /** Coach links are decided by an admin; player links by an admin or an approved coach of that team. */
    fun decide(p: Principal, linkId: String, approve: Boolean): AccountLink = Db.tx { c ->
        val id = linkId.toLongOrNull() ?: throw UserError("Unknown link")
        val link = byId(c, id) ?: throw UserError("Unknown link")
        if (link.status != LinkStatus.PENDING) throw UserError("This link was already decided")
        val coachTeam = approved(p)?.takeIf { it.role == Role.COACH }?.teamId
        val allowed = p.isAdmin || (link.role == Role.PLAYER && link.teamId == coachTeam)
        if (!allowed) throw UserError(if (link.role == Role.COACH) "Only an admin can approve coaches" else "Only this team's coach can approve players")
        c.exec(
            "update account_links set status = ?, decided_by = ?, decided_at = now() where id = ?",
            listOf(if (approve) "APPROVED" else "REJECTED", p.userId, id),
        )
        byId(c, id)!!
    }

    /** Drops the user's current link (pending or approved) so they can ask for a different one. */
    fun removeMine(p: Principal): Boolean = Db.use { c ->
        c.exec("update account_links set status = 'REMOVED' where user_id = ? and $ACTIVE", listOf(p.userId)) > 0
    }

    /** For the command line: approve the pending link of [email]. */
    fun approveByEmail(email: String): AccountLink? = Db.tx { c ->
        val id = c.query(
            "select l.id from account_links l join users u on u.id = l.user_id where u.email = ? and l.status = 'PENDING'",
            listOf(email.trim().lowercase()),
        ) { it.getLong(1) }.firstOrNull() ?: return@tx null
        c.exec("update account_links set status = 'APPROVED', decided_at = now() where id = ?", listOf(id))
        byId(c, id)
    }

    fun allLinks(): List<AccountLink> = Db.use { c ->
        c.query("select l.*, u.email from account_links l join users u on u.id = l.user_id where l.status <> 'REMOVED' order by l.created_at") { linkOf(it) }
    }

    private fun byId(c: Connection, id: Long): AccountLink? =
        c.query("select l.*, u.email from account_links l join users u on u.id = l.user_id where l.id = ?", listOf(id)) { linkOf(it) }
            .firstOrNull()

    private fun linkOf(r: ResultSet) = AccountLink(
        id = ID(r.getLong("id").toString()),
        role = Role.valueOf(r.getString("role")),
        status = LinkStatus.valueOf(r.getString("status")),
        displayName = r.getString("display_name"),
        email = r.getString("email"),
        createdAt = r.getObject("created_at", java.time.OffsetDateTime::class.java).toInstant().toString(),
        teamId = r.getString("team_id"),
        personId = r.getString("person_id"),
    )
}
