package dev.bballmaps

import dev.bballmaps.api.Ask
import dev.bballmaps.api.AskScreen
import dev.bballmaps.api.ChartViewKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AskTest {
    private val known = setOf("team:2", "player:4065648", "game:401937080")
    private fun exists(kind: String, id: String) = "$kind:$id" in known

    @Test
    fun `routes to a player chart with filters`() {
        val r = Ask.parse(
            """{"answer": "Tatum's zones this season.", "screen": "PLAYER", "teamId": null, "playerId": "4065648",
               "gameId": null, "analyzeGame": false, "made": null, "period": 4, "lastNGames": 10, "view": "ZONES"}""",
            ::exists,
        )
        assertEquals(AskScreen.PLAYER, r.result.screen)
        assertEquals("4065648", r.result.playerId)
        assertEquals(4, r.result.period)
        assertEquals(10, r.result.lastNGames)
        assertEquals(ChartViewKind.ZONES, r.result.view)
    }

    @Test
    fun `falls back to home when the id does not exist`() {
        val r = Ask.parse(
            """{"answer": "x", "screen": "GAME", "teamId": null, "playerId": null, "gameId": "999",
               "analyzeGame": true, "made": null, "period": null, "lastNGames": null, "view": null}""",
            ::exists,
        )
        assertEquals(AskScreen.HOME, r.screen)
        assertNull(r.gameId)
    }

    @Test
    fun `keeps a game route and whether to analyze it`() {
        val r = Ask.parse(
            """{"answer": "x", "screen": "GAME", "teamId": "2", "playerId": null, "gameId": "401937080",
               "analyzeGame": true, "made": null, "period": 9, "lastNGames": null, "view": null}""",
            ::exists,
        )
        assertEquals(AskScreen.GAME, r.screen)
        assertTrue(r.analyzeGame)
        assertNull(r.result.period) // out of range
    }
}
