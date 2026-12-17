package dev.bballmaps.domain

import dev.bballmaps.domain.model.Access
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.LinkStatus
import dev.bballmaps.domain.model.Me
import dev.bballmaps.domain.model.Role
import dev.bballmaps.domain.usecase.accessFor
import kotlin.test.Test
import kotlin.test.assertIs

class AccessTest {
    private fun me(role: Role, status: LinkStatus) =
        Me("a@b.co", false, AccountLink("1", role, status, "Jayson Tatum", "a@b.co", celtics, tatum))

    @Test fun `no user is signed out`() { assertIs<Access.SignedOut>(accessFor(null)) }
    @Test fun `no link needs one`() { assertIs<Access.NeedsLink>(accessFor(Me("a@b.co", false, null))) }
    @Test fun `removed link needs a new one`() { assertIs<Access.NeedsLink>(accessFor(me(Role.PLAYER, LinkStatus.REMOVED))) }
    @Test fun `pending link waits`() { assertIs<Access.Waiting>(accessFor(me(Role.COACH, LinkStatus.PENDING))) }
    @Test fun `rejected link says so`() { assertIs<Access.Rejected>(accessFor(me(Role.PLAYER, LinkStatus.REJECTED))) }
    @Test fun `approved coach gets the coach home`() { assertIs<Access.Coach>(accessFor(me(Role.COACH, LinkStatus.APPROVED))) }
    @Test fun `approved player gets the player home`() { assertIs<Access.Player>(accessFor(me(Role.PLAYER, LinkStatus.APPROVED))) }
}
