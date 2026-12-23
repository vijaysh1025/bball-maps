package dev.bballmaps

import dev.bballmaps.domain.Court
import dev.bballmaps.domain.ShotZone
import dev.bballmaps.ingest.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NormalizerTest {
    private fun summary(plays: String) = Json.parseToJsonElement(
        """
        {
          "header": {
            "season": {"year": 2027, "type": 2},
            "competitions": [{
              "date": "2026-12-09T00:00Z",
              "status": {"type": {"name": "STATUS_FINAL"}},
              "competitors": [
                {"homeAway": "home", "id": "1", "score": "97"},
                {"homeAway": "away", "id": "2", "score": "111"}
              ]
            }]
          },
          "boxscore": {"players": [{"team": {"id": "2"}, "statistics": [{"athletes": [
            {"athlete": {"id": "p1", "displayName": "Player One", "jersey": "7", "position": {"abbreviation": "G"}}}
          ]}]}]},
          "plays": $plays
        }
        """.trimIndent(),
    ).jsonObject

    @Test
    fun `parses a made jumper with an assist and converts y to baseline feet`() {
        val d = Normalizer.summary("g1", summary("""[{
            "id": "s1", "shootingPlay": true, "scoringPlay": true, "pointsAttempted": 2, "scoreValue": 2,
            "coordinate": {"x": 25, "y": 13}, "team": {"id": "2"},
            "participants": [{"athlete": {"id": "p1"}}, {"athlete": {"id": "p2"}}],
            "period": {"number": 1}, "clock": {"displayValue": "11:45"},
            "type": {"text": "Jump Shot"}, "text": "Player One makes 12-foot two point shot (Player Two assists)"
        }]"""))!!
        val s = d.shots.single()
        assertEquals("2027", d.game.season.toString())
        assertEquals(java.time.LocalDate.of(2026, 12, 8), d.game.gameDate) // 7pm ET the day before UTC midnight
        assertEquals(17.25, s.y)
        assertEquals(12, s.distanceFt)
        assertEquals("p2", s.assisterId)
        assertEquals("1", s.opponentId)
        assertEquals(false, s.isHome)
        assertEquals(ShotZone.PAINT.name, s.zone) // straight-on 12-footer is inside the 19-ft key
        assertEquals(1, d.players.size)
    }

    @Test
    fun `drops free throws and sentinel coordinates, keeps blockers off misses`() {
        val d = Normalizer.summary("g1", summary("""[
          {"id": "ft", "shootingPlay": true, "pointsAttempted": 1, "coordinate": {"x": -214748340, "y": -214748365},
           "team": {"id": "1"}, "participants": [{"athlete": {"id": "p3"}}]},
          {"id": "m", "shootingPlay": true, "scoringPlay": false, "pointsAttempted": 3,
           "coordinate": {"x": 2, "y": 1}, "team": {"id": "1"},
           "participants": [{"athlete": {"id": "p3"}}, {"athlete": {"id": "blocker"}}],
           "period": {"number": 4}, "clock": {"displayValue": "0:03"}, "type": {"text": "Jump Shot"}, "text": "misses 23-foot three"}
        ]"""))!!
        val s = d.shots.single()
        assertEquals("m", s.id)
        assertNull(s.assisterId)
        assertEquals(0, s.points)
        assertEquals(ShotZone.LEFT_CORNER_3.name, s.zone)
    }

    @Test
    fun `keeps every play in order with scores, including free throws`() {
        val d = Normalizer.summary("g1", summary("""[
          {"id": "j", "sequenceNumber": "4", "type": {"text": "Jumpball"}, "text": "Jump ball", "awayScore": 0, "homeScore": 0,
           "period": {"number": 1}, "clock": {"displayValue": "12:00"}, "team": {"id": "1"},
           "participants": [{"athlete": {"id": "p3"}}]},
          {"id": "ft", "sequenceNumber": "9", "shootingPlay": true, "scoringPlay": true, "scoreValue": 1, "pointsAttempted": 1,
           "type": {"text": "Free Throw - 1 of 2"}, "text": "p3 makes free throw 1 of 2", "awayScore": 0, "homeScore": 1,
           "period": {"number": 1}, "clock": {"displayValue": "11:02"}, "team": {"id": "1"},
           "participants": [{"athlete": {"id": "p3"}}]},
          {"id": "to", "type": {"text": "Bad Pass\nTurnover"}, "text": "p1 bad pass", "period": {"number": 1},
           "clock": {"displayValue": "10:40"}, "team": {"id": "2"}, "participants": [{"athlete": {"id": "p1"}}]}
        ]"""))!!
        assertEquals(listOf("j", "ft", "to"), d.plays.map { it.id })
        assertEquals(listOf(4, 9, 10), d.plays.map { it.seq })
        val ft = d.plays[1]
        assertEquals(1, ft.homeScore)
        assertEquals(1, ft.pointsAttempted)
        assertEquals(true, ft.scoringPlay)
        assertEquals("p3", ft.athleteId)
        assertEquals("Bad Pass Turnover", d.plays[2].type)
        assertEquals(0, d.shots.size)
    }

    @Test
    fun `zones`() {
        assertEquals(ShotZone.RESTRICTED_AREA, Court.zone(25.0, 6.0, 2))
        assertEquals(ShotZone.PAINT, Court.zone(20.0, 15.0, 2))
        assertEquals(ShotZone.MIDRANGE, Court.zone(5.0, 10.0, 2))
        assertEquals(ShotZone.RIGHT_CORNER_3, Court.zone(48.0, 8.0, 3))
        assertEquals(ShotZone.ABOVE_BREAK_3, Court.zone(25.0, 30.0, 3))
        assertEquals(ShotZone.BACKCOURT, Court.zone(25.0, 60.0, 3))
    }

    @Test
    fun `reads the head coach from a roster`() {
        val roster = Json.parseToJsonElement(
            """{"athletes": [], "coach": [{"id": "c9", "firstName": "Joe", "lastName": "Coach"}, {"firstName": "No", "lastName": "Id"}]}""",
        ).jsonObject
        val coaches = Normalizer.coaches(roster, "5")
        assertEquals(listOf(dev.bballmaps.ingest.CoachRow("c9", "Joe Coach", "5")), coaches)
    }

    @Test
    fun `reads starters and minutes from the box score`() {
        val json = Json.parseToJsonElement(
            """
            {
              "header": {"season": {"year": 2027, "type": 2}, "competitions": [{"date": "2026-12-09T00:00Z",
                "status": {"type": {"name": "STATUS_FINAL"}},
                "competitors": [{"homeAway": "home", "id": "1"}, {"homeAway": "away", "id": "2"}]}]},
              "boxscore": {"players": [{"team": {"id": "2"}, "statistics": [{
                "keys": ["minutes", "points"],
                "athletes": [
                  {"starter": true, "athlete": {"id": "p1", "displayName": "One"}, "stats": ["34", "20"]},
                  {"starter": false, "athlete": {"id": "p2", "displayName": "Two"}, "stats": ["12", "4"]},
                  {"starter": false, "didNotPlay": true, "athlete": {"id": "p3", "displayName": "Three"}, "stats": []}
                ]}]}]},
              "plays": []
            }
            """.trimIndent(),
        ).jsonObject
        val apps = Normalizer.summary("401", json)!!.appearances
        assertEquals(
            listOf(
                dev.bballmaps.ingest.AppearanceRow("401", "p1", "2", true, 34),
                dev.bballmaps.ingest.AppearanceRow("401", "p2", "2", false, 12),
            ),
            apps,
        )
    }
}
