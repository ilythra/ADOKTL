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

        val expectedTotalDeg = doubleArrayOf(-550.0, 0.0, -350.0, -360.0, -270.0, 0.0, -100.0, -360.0, 0.0)
        for (i in expectedTotalDeg.indices) {
            assertEquals(
                expectedTotalDeg[i],
                chart.tileTotalAngle[i] * 180.0 / PI,
                1e-4,
                "tileTotalAngle[$i]"
            )
        }

        val expectedTimes = doubleArrayOf(
            0.0, 1.8333333333, 1.8333333333, 3.0, 4.2, 5.1, 5.1, 5.4333333333, 6.6333333333, 6.6333333333
        )
        for (i in expectedTimes.indices) {
            assertEquals(expectedTimes[i], chart.tileStartTimes[i], 1e-5, "tileStartTimes[$i]")
        }

        // The zero-duration midspin must not change the active tile at its start.
        assertEquals(2, chart.tileIndexAt(1.8333333333 + 1e-6))
        assertEquals(3, chart.tileIndexAt(3.0 + 1e-6))
    }
}
