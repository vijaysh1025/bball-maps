package dev.bballmaps

import dev.bballmaps.api.AskGame
import dev.bballmaps.api.HomeAway
import dev.bballmaps.domain.ShotZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AskGameTest {
    @Test
    fun `parses a structured answer and drops values the app can't use`() {
        val a = AskGame.parse(
            """
            {"answer": "Green went 2/9 from three.", "team": "AWAY", "playerId": "4437244", "made": false,
             "periods": [4, 11], "pointsAttempted": 3, "zones": ["ABOVE_BREAK_3", "NOT_A_ZONE"],
             "highlightPlayIds": ["401937106147"], "focusPlayId": null}
            """.trimIndent(),
        )
        assertEquals(HomeAway.AWAY, a.team)
        assertEquals("4437244", a.playerId?.value)
        assertEquals(false, a.made)
        assertEquals(listOf(4), a.periods)
        assertEquals(3, a.pointsAttempted)
        assertEquals(listOf(ShotZone.ABOVE_BREAK_3), a.zones)
        assertEquals(listOf("401937106147"), a.highlightPlayIds.map { it.value })
        assertNull(a.focusPlayId)
    }
}
