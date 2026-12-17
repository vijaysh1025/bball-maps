package dev.bballmaps.domain

import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Position
import dev.bballmaps.domain.usecase.AssignmentRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AssignmentRulesTest {
    private val names = mapOf("a" to "Alpha", "b" to "Bravo")
    private val lebron = Player("x1", "LeBron James", "SF", "23", null, null)
    private val davis = Player("x2", "Anthony Davis", "PF", "3", null, null)

    @Test
    fun `empty rows are not saved`() {
        val rows = listOf(AssignmentDraft("a"), AssignmentDraft("b", position = Position.C))
        assertEquals(listOf("b"), AssignmentRules.toSave(rows).map { it.playerId })
    }

    @Test
    fun `same primary and secondary is refused`() {
        val rows = listOf(AssignmentDraft("a", primaryOpponentId = "x1", secondaryOpponentId = "x1"))
        assertEquals("Alpha has the same primary and secondary matchup", AssignmentRules.problem(rows, names))
    }

    @Test
    fun `secondary without primary is refused`() {
        val rows = listOf(AssignmentDraft("b", secondaryOpponentId = "x1"))
        assertEquals("Bravo has a secondary matchup but no primary", AssignmentRules.problem(rows, names))
    }

    @Test
    fun `submitting needs at least one primary matchup`() {
        assertEquals("Assign at least one player before submitting", AssignmentRules.submitProblem(emptyList(), names))
        val positionsOnly = listOf(AssignmentDraft("a", position = Position.PG))
        assertEquals("Give at least one player a primary matchup", AssignmentRules.submitProblem(positionsOnly, names))
        val ok = listOf(AssignmentDraft("a", position = Position.PG, primaryOpponentId = "x1"))
        assertNull(AssignmentRules.submitProblem(ok, names))
    }

    @Test
    fun `lists open positions and unguarded opponents`() {
        val rows = listOf(AssignmentDraft("a", position = Position.PG, primaryOpponentId = "x1"))
        assertEquals(listOf(Position.SG, Position.SF, Position.PF, Position.C), AssignmentRules.missingPositions(rows))
        assertEquals(listOf(davis), AssignmentRules.unguarded(rows, listOf(lebron, davis)))
    }
}
