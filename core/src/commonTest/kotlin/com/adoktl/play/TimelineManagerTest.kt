package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class TimelineManagerTest {

    @Test
    fun moveTrackInterpolatesPosition() {
        val json = """
            {
              "settings": {
                "bpm": 100, "rotation": 0, "countdownTicks": 4,
                "separateCountdownTime": false, "pitch": 100,
                "trackColor": "ffffff", "secondaryTrackColor": "ffffff",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0],
              "actions": [
                {
                  "floor": 0, "eventType": "MoveTrack",
                  "startTile": [0, "ThisTile"], "endTile": [0, "ThisTile"],
                  "duration": 1, "positionOffset": [1, 0], "ease": "Linear"
                }
              ]
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val timeline = TimelineManager(level, chart, basesOf(chart))

        val start = timeline.sampleTile(0, 0.0)
        assertNotNull(start)
        assertEquals(0.0, start.x, 1e-6)

        val mid = timeline.sampleTile(0, 0.3)
        assertNotNull(mid)
        assertEquals(0.5, mid.x, 1e-3)

        val end = timeline.sampleTile(0, 0.7)
        assertNotNull(end)
        assertEquals(1.0, end.x, 1e-6)
    }

    @Test
    fun animateTrackFadeStartsInvisible() {
        val json = """
            {
              "settings": {
                "bpm": 100, "rotation": 0, "countdownTicks": 4,
                "separateCountdownTime": false, "pitch": 100,
                "trackAnimation": "Fade", "beatsAhead": 3,
                "trackColor": "ffffff", "secondaryTrackColor": "ffffff",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0],
              "actions": []
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val timeline = TimelineManager(level, chart, basesOf(chart))

        val atZero = timeline.sampleTile(0, 0.0)
        assertNotNull(atZero)
        assertEquals(0.0, atZero.opacity, 1e-6)

        val later = timeline.sampleTile(0, 0.5)
        assertNotNull(later)
        assertEquals(1.0, later.opacity, 1e-3)
    }

    private fun basesOf(chart: Chart): TileBases = TileBases(
        count = chart.count,
        posX = chart.tileX,
        posY = chart.tileY,
        rotRad = DoubleArray(chart.count) { chart.positionTrack.rotation.getOrElse(it) { 0.0 } * Math.PI / 180.0 },
        scaleX = DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
        scaleY = DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
        opacity = DoubleArray(chart.count) { chart.positionTrack.opacity.getOrElse(it) { 1.0 } }
    )
}
