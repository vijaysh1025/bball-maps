package dev.bballmaps.domain

import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Position
import dev.bballmaps.domain.model.RotationPlayer
import dev.bballmaps.domain.usecase.AssignmentSuggester
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AssignmentSuggesterTest {
    private fun r(id: String, pos: String?, starter: Boolean, games: Int = 10) =
        RotationPlayer(Player(id, id, pos, null, null, null), games, if (starter) games else 0, 20.0, 10.0, starter)

    // ESPN often lists only G, F and C
    private val ours = listOf(
        r("o-c", "C", true), r("o-g1", "G", true), r("o-f1", "F", true), r("o-g2", "G", true), r("o-f2", "F", true),
        r("o-g3", "G", false), r("o-c2", "C", false), r("o-deep", "F", false, games = 0),
    )
    private val theirs = listOf(
        r("t-pg", "PG", true), r("t-sg", "SG", true), r("t-sf", "SF", true), r("t-pf", "PF", true), r("t-c", "C", true),
        r("t-bc", "C", false), r("t-bg", "PG", false),
    )

    @Test
    fun `starters get distinct positions and guard the starter at their spot`() {
        val board = AssignmentSuggester.suggest(ours, theirs)
        val starters = board.drafts.take(5)
        assertEquals(Position.entries, starters.map { it.position })
        assertEquals(listOf("t-pg", "t-sg", "t-sf", "t-pf", "t-c"), starters.map { it.primaryOpponentId })
        assertEquals("o-c", starters.last().playerId)
        assertEquals(setOf("o-c", "o-g1", "o-f1", "o-g2", "o-f2"), board.ourStarters)
    }

    @Test
    fun `starters' secondary is the closest-position reserve`() {
        val board = AssignmentSuggester.suggest(ours, theirs)
        assertEquals("t-bg", board.drafts.first { it.position == Position.PG && it.playerId in board.ourStarters }.secondaryOpponentId)
        assertEquals("t-bc", board.drafts.first { it.playerId == "o-c" }.secondaryOpponentId)
    }

    @Test
    fun `reserves take reserves by position, then the starter at their spot`() {
        val board = AssignmentSuggester.suggest(ours, theirs)
        val g3 = board.drafts.first { it.playerId == "o-g3" }
        assertEquals(Position.PG, g3.position)
        assertEquals("t-bg", g3.primaryOpponentId)
        assertEquals("t-pg", g3.secondaryOpponentId)
        val c2 = board.drafts.first { it.playerId == "o-c2" }
        assertEquals("t-bc", c2.primaryOpponentId)
        assertEquals("t-c", c2.secondaryOpponentId)
    }

    @Test
    fun `players who haven't played are left blank`() {
        val deep = AssignmentSuggester.suggest(ours, theirs).drafts.first { it.playerId == "o-deep" }
        assertNull(deep.position)
        assertNull(deep.primaryOpponentId)
    }

    @Test
    fun `missing starter flags fall back to the most-used players`() {
        val noFlags = ours.map { it.copy(isStarter = false) }
        assertEquals(5, AssignmentSuggester.starters(noFlags).size)
    }
}
