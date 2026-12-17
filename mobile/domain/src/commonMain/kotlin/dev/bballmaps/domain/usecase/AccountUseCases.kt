package dev.bballmaps.domain.usecase

import dev.bballmaps.core.AppError
import dev.bballmaps.core.AppResult
import dev.bballmaps.core.map
import dev.bballmaps.domain.model.Access
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.Coach
import dev.bballmaps.domain.model.CodeRequest
import dev.bballmaps.domain.model.LinkStatus
import dev.bballmaps.domain.model.Me
import dev.bballmaps.domain.model.Role
import dev.bballmaps.domain.repository.AccountRepository

/** Where a user lands: nowhere until linked, a waiting screen until approved, then their role's home. */
fun accessFor(me: Me?): Access {
    if (me == null) return Access.SignedOut
    val link = me.link ?: return Access.NeedsLink(me)
    return when (link.status) {
        LinkStatus.PENDING -> Access.Waiting(me, link)
        LinkStatus.REJECTED -> Access.Rejected(me, link)
        LinkStatus.REMOVED -> Access.NeedsLink(me)
        LinkStatus.APPROVED -> if (link.role == Role.COACH) Access.Coach(me, link) else Access.Player(me, link)
    }
}

/** Who is signed in, and so which screens they get. Without a stored session there is no network call. */
class GetAccessUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(): AppResult<Access> =
        if (!repository.hasSession()) AppResult.Success(Access.SignedOut)
        else repository.me().map(::accessFor)
}

class RequestCodeUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(email: String): AppResult<CodeRequest> {
        val e = email.trim()
        if (!isEmail(e)) return AppResult.Failure(AppError.Server("Enter a valid email address"))
        return repository.requestCode(e)
    }

    companion object {
        fun isEmail(s: String) = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""").matches(s.trim())
    }
}

class VerifyCodeUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(email: String, code: String): AppResult<Access> {
        val c = code.filter { it.isDigit() }
        if (c.length != 6) return AppResult.Failure(AppError.Server("The code has 6 digits"))
        return repository.verifyCode(email.trim(), c).map(::accessFor)
    }
}

class SignOutUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(): AppResult<Unit> = repository.signOut()
}

class GetCoachesUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(teamId: String): AppResult<List<Coach>> = repository.coaches(teamId)
}

/**
 * Asks to be linked: a player picks themselves ([personId]); a coach picks a listed coach, or
 * leaves [personId] null and types their [name].
 */
class RequestLinkUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(role: Role, teamId: String, personId: String?, name: String?): AppResult<AccountLink> {
        if (role == Role.PLAYER && personId == null) return AppResult.Failure(AppError.Server("Pick yourself from the roster"))
        if (role == Role.COACH && personId == null && (name?.trim()?.length ?: 0) < 2) {
            return AppResult.Failure(AppError.Server("Enter your name"))
        }
        return repository.requestLink(role, teamId, personId, name?.trim())
    }
}

class RemoveMyLinkUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(): AppResult<Unit> = repository.removeMyLink()
}

/** Links waiting on this user: their team's players for a coach, everyone for an admin. */
class GetPendingLinksUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(): AppResult<List<AccountLink>> = repository.pendingLinks()
}

class DecideLinkUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(linkId: String, approve: Boolean): AppResult<AccountLink> = repository.decideLink(linkId, approve)
}
