package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MultiPlanetAndHoldIndicatorTest {

    private fun assertDirectionMatches(expectedRad: Double, actualRad: Double, msg: String) {
        val dot = cos(expectedRad) * cos(actualRad) + sin(expectedRad) * sin(actualRad)
        assertTrue(dot > 0.99, "$msg: expected ${expectedRad * 180.0 / PI} deg, got ${actualRad * 180.0 / PI} deg")
    }

    @Test
    fun holdIconPointsTowardTileEndPositionAcrossDirections() {
        val cases = listOf(
            0 to 0.0,
            90 to PI / 2.0,
            180 to PI,
            270 to -PI / 2.0
        )
        for ((deg, expectedRad) in cases) {
            val json = """
                {
                  "settings": { "bpm": 120, "countdownTicks": 4, "separateCountdownTime": false },
                  "angleData": [0, $deg, $deg, $deg],
                  "actions": [
                    { "floor": 1, "eventType": "Hold", "duration": 0, "distanceMultiplier": 100 }
                  ]
                }
            """.trimIndent()
            val level = LevelParser.parse(json)
            val chart = Chart(level)
            val icons = FloorIconResolver.resolve(level, chart)

            assertEquals(9, icons[1].type, "Short hold at floor 1 ($deg deg) must use HoldShort icon")
            assertDirectionMatches(expectedRad, icons[1].angleRad, "HoldShort at $deg deg")

            val longJson = """
                {
                  "settings": { "bpm": 120, "countdownTicks": 4, "separateCountdownTime": false },
                  "angleData": [0, $deg, $deg, $deg],
                  "actions": [
                    { "floor": 1, "eventType": "Hold", "duration": 3, "distanceMultiplier": 100 }
                  ]
                }
            """.trimIndent()
            val longLevel = LevelParser.parse(longJson)
            val longChart = Chart(longLevel)
            val longIcons = FloorIconResolver.resolve(longLevel, longChart)
            assertEquals(10, longIcons[1].type, "Long hold at floor 1 ($deg deg) must use HoldLong icon")
            assertDirectionMatches(expectedRad, longIcons[1].angleRad, "HoldLong at $deg deg")
        }
    }

    @Test
    fun multiPlanetSnapshotProducesUpcomingCuesAndCircumcircleOrbit() {
        val json = """
            {
              "settings": { "bpm": 120, "countdownTicks": 4, "separateCountdownTime": false },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
              "actions": [
                { "floor": 2, "eventType": "MultiPlanet", "planets": "Three" },
                { "floor": 6, "eventType": "MultiPlanet", "planets": "Four" },
                { "floor": 8, "eventType": "MultiPlanet", "planets": "Two" }
              ]
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        player.start(manual = false)

        // At preview/start: floor 2 MultiPlanet cue should be emitted ahead of crossing
        val startSnap = player.snapshot(0.0, includeTrails = false)
        val startMp = assertNotNull(startSnap.multiPlanet)
        assertEquals(2, startMp.planetCount)
        val upcoming3 = startMp.cues.firstOrNull { it.floor == 2 }
        assertNotNull(upcoming3, "Expected upcoming MultiPlanet cue at floor 2")
        assertEquals(3, upcoming3.targetPlanets)
        assertEquals(2, upcoming3.prevPlanets)

        // Advance into the 3-planet section (between tile 2 and tile 6)
        val t3 = player.chart.tileStartTimes[3] + 0.05
        player.seekToLevelTime(t3)
        val snap3 = player.snapshot(t3, includeTrails = false)
        val mp3 = assertNotNull(snap3.multiPlanet)
        assertEquals(3, mp3.planetCount)
        assertEquals(3, snap3.planets.size)
        assertTrue(mp3.orbitRadius > 0.1, "3-planet circumcircle radius must be positive")
        for (p in snap3.planets) {
            val d = hypot(p.x - mp3.orbitCenterX, p.y - mp3.orbitCenterY)
            assertEquals(mp3.orbitRadius, d, 1e-4, "Planet ${p.id} must lie on shared orbit circumcircle")
        }

        // Advance into the 4-planet section (tile 6..8)
        val t4 = player.chart.tileStartTimes[6] + 0.02
        player.seekToLevelTime(t4)
        val snap4 = player.snapshot(t4, includeTrails = false)
        val mp4 = assertNotNull(snap4.multiPlanet)
        assertEquals(4, mp4.planetCount)
        assertEquals(4, snap4.planets.size)
        val activeCue4 = mp4.cues.firstOrNull { it.floor == 6 }
        assertNotNull(activeCue4, "Expected MultiPlanet cue at floor 6")
        assertTrue(activeCue4.triggerBurst > 0f, "Trigger burst must fire right after crossing floor 6")
    }
}
