package dev.bballmaps.domain.model

enum class Role { COACH, PLAYER }

enum class LinkStatus { PENDING, APPROVED, REJECTED, REMOVED }

/** Who an account is in real life: a coach or a player of one team. Access follows an approved link. */
data class AccountLink(
    val id: String,
    val role: Role,
    val status: LinkStatus,
    /** The coach's or player's name. */
    val displayName: String,
    /** The account that asked for the link. */
    val email: String,
    val team: Team?,
    /** For a player link. */
    val player: Player?,
)

/** The signed-in user. */
data class Me(val email: String, val isAdmin: Boolean, val link: AccountLink?)

/** A coach ESPN lists for a team (usually only the head coach). */
data class Coach(val id: String, val fullName: String)

/** The answer to "send me a code". [devCode] is the code itself while the server has no email yet. */
data class CodeRequest(val devCode: String?)

/** Where a signed-in user lands, decided by their link. */
sealed interface Access {
    data object SignedOut : Access
    /** Signed in but not linked to anyone yet. */
    data class NeedsLink(val me: Me) : Access
    data class Waiting(val me: Me, val link: AccountLink) : Access
    data class Rejected(val me: Me, val link: AccountLink) : Access
    data class Coach(val me: Me, val link: AccountLink) : Access
    data class Player(val me: Me, val link: AccountLink) : Access
}
