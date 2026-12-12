package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals

class ChartHairpinTest {

    private val json = """
        {
          "settings": {
            "bpm": 100, "rotation": 0, "countdownTicks": 4,
            "separateCountdownTime": false, "pitch": 100, "volume": 100, "offset": 0,
            "trackColor": "debb7b", "secondaryTrackColor": "ffffff",
            "trackStyle": "Standard", "tileShape": "Long", "backgroundColor": "000000"
          },
          "angleData": [350, 999, 0, 180, 90, 999, 350, 170, 999, 90],
          "actions": []
        }
    """.trimIndent()

    @Test
    fun hairpinFollowedByMidspinMatchesReference() {
        val chart = Chart(LevelParser.parse(json))

        val expectedAngles = doubleArrayOf(190.0, 0.0, 350.0, 360.0, 270.0, 0.0, 100.0, 360.0, 0.0, 80.0)
        for (i in expectedAngles.indices) {
            assertEquals(expectedAngles[i], chart.tileAngles[i], 1e-4, "tileAngles[$i]")
        }

        val expectedTotalDeg = doubleArrayOf(-730.0, 0.0, -350.0, -360.0, -270.0, 0.0, -100.0, -360.0, 0.0)
        for (i in expectedTotalDeg.indices) {
            assertEquals(
                expectedTotalDeg[i],
                chart.tileTotalAngle[i] * 180.0 / PI,
                1e-4,
                "tileTotalAngle[$i]"
            )
        }

        val expectedTimes = doubleArrayOf(
            0.0, 2.4333333333, 2.4333333333, 3.6, 4.8, 5.7, 5.7, 6.0333333333, 7.2333333333, 7.2333333333
        )
        for (i in expectedTimes.indices) {
            assertEquals(expectedTimes[i], chart.tileStartTimes[i], 1e-5, "tileStartTimes[$i]")
        }

        // The zero-duration midspin must not change the active tile at its start.
        assertEquals(2, chart.tileIndexAt(2.4333333333 + 1e-6))
        assertEquals(3, chart.tileIndexAt(3.6 + 1e-6))
    }

    @Test
    fun tileZeroNon180RelativeAngleMatchesOfficialTimingAndLanding() {
        // tile 0 turns 90 deg up (relativeAngle = 90), then tile 1 goes right (angleData[1] = 0 -> relativeAngle = 90)
        val json = """
            {
              "settings": {
                "bpm": 120, "rotation": 45, "countdownTicks": 4,
                "separateCountdownTime": true, "pitch": 100, "offset": 250
              },
              "angleData": [90, 0, 0],
              "actions": []
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val chart = Chart(level)
        // Official scrLevelMaker: (4 - 1)*180 + 90 = 630 deg = 3.5 beats = 1.75s at 120 BPM
        assertEquals(90.0, chart.tileAngles[0], 1e-6)
        assertEquals(-630.0, chart.tileTotalAngle[0] * 180.0 / PI, 1e-6)
        assertEquals(1.75, chart.tileStartTimes[1], 1e-6)
        // tile 1 turns from -Y (270 deg) CW to +X (0 deg) = 270 deg = 1.5 beats = 0.75s -> lands at t = 2.5s
        assertEquals(2.5, chart.tileStartTimes[2], 1e-6)
        assertEquals(0.25, chart.timeOrigin(), 1e-6)

        // At t = 1.75s - eps (just before hitting tile 1), moving planet must land on tile 1 (0, 1)
        val player = LevelPlayer(level)
        player.seekToLevelTime(chart.tileStartTimes[1] - 1e-6)
        val snap = player.snapshot(0.0)
        val mover = snap.planets.single { it.moving }
        assertEquals(chart.tileX[1], mover.x, 1e-4)
        assertEquals(chart.tileY[1], mover.y, 1e-4)

        // Twirl on tile 0 with angleData[0] = 90 -> CCW sweep 270 deg => (3*180 + 270) = 810 deg = 4.5 beats = 2.25s
        val twirlJson = """
            {
              "settings": { "bpm": 120, "countdownTicks": 4, "separateCountdownTime": false },
              "angleData": [90, 0],
              "actions": [{ "floor": 0, "eventType": "Twirl" }]
            }
        """.trimIndent()
        val twirlLevel = LevelParser.parse(twirlJson)
        val twirlPlayer = LevelPlayer(twirlLevel)
        assertEquals(270.0, twirlPlayer.chart.tileAngles[0], 1e-6)
        assertEquals(810.0, twirlPlayer.chart.tileTotalAngle[0] * 180.0 / PI, 1e-6)
        assertEquals(2.25, twirlPlayer.chart.tileStartTimes[1], 1e-6)
        twirlPlayer.seekToLevelTime(twirlPlayer.chart.tileStartTimes[1] - 1e-6)
        val twirlMover = twirlPlayer.snapshot(0.0).planets.single { it.moving }
        assertEquals(twirlPlayer.chart.tileX[1], twirlMover.x, 1e-4)
        assertEquals(twirlPlayer.chart.tileY[1], twirlMover.y, 1e-4)
    }
}
