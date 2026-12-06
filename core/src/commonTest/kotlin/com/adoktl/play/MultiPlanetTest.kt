package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MultiPlanetTest {

    private val json = """
        {
          "settings": {
            "bpm": 100, "rotation": 0, "countdownTicks": 4,
            "separateCountdownTime": false, "pitch": 100,
            "trackColor": "ffffff", "secondaryTrackColor": "ffffff",
            "backgroundColor": "000000"
          },
          "angleData": [0, 0, 0, 0, 0, 0, 0, 0],
          "actions": [
            { "floor": 1, "eventType": "MultiPlanet", "planets": "ThreePlanets" },
            { "floor": 4, "eventType": "MultiPlanet", "planets": "TwoPlanets" }
          ]
        }
    """.trimIndent()

    @Test
    fun multiPlanetCountsAndLayout() {
        val level = LevelParser.parse(json)
        val chart = Chart(level)
        assertEquals(2, chart.tileNumPlanets[0])
        assertEquals(3, chart.tileNumPlanets[1])
        assertEquals(3, chart.tileNumPlanets[3])
        assertEquals(2, chart.tileNumPlanets[4])

        val timeline = TimelineManager(
            level, chart,
            TileBases(
                chart.count, chart.tileX, chart.tileY,
                DoubleArray(chart.count) { chart.positionTrack.rotation.getOrElse(it) { 0.0 } * Math.PI / 180.0 },
                DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
                DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
                DoubleArray(chart.count) { chart.positionTrack.opacity.getOrElse(it) { 1.0 } }
            )
        )
        val motion = PlanetMotion(chart, timeline)
        val out = ArrayList<PlanetState>()

        val t1 = chart.tileStartTimes[1] + 0.01
        motion.compute(t1, 1, out)
        assertEquals(3, out.size, "three planets active after MultiPlanet")
        assertTrue(out.map { it.id }.toSet().size == 3)

        val t4 = chart.tileStartTimes[4] + 0.01
        motion.compute(t4, 4, out)
        assertEquals(2, out.size, "back to two planets")
    }
}
