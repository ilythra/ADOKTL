package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrailSystemTest {

    private fun buildChartMotion(json: String): Triple<com.adoktl.level.LevelData, Chart, PlanetMotion> {
        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val timeline = TimelineManager(
            level, chart,
            TileBases(
                chart.count, chart.tileX, chart.tileY,
                DoubleArray(chart.count) { chart.positionTrack.rotation.getOrElse(it) { 0.0 } * PI / 180.0 },
                DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
                DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
                DoubleArray(chart.count) { chart.positionTrack.opacity.getOrElse(it) { 1.0 } }
            )
        )
        return Triple(level, chart, PlanetMotion(chart, timeline))
    }

    @Test
    fun bpmAdaptiveSamplingAndCapAndFixedMode() {
        val angles = List(40) { 0 }.joinToString(", ")
        val json600 = """
            {
              "settings": { "bpm": 600, "countdownTicks": 4, "separateCountdownTime": false, "pitch": 100 },
              "angleData": [$angles]
            }
        """.trimIndent()
        val (_, chart600, motion600) = buildChartMotion(json600)
        val t600 = chart600.tileStartTimes[15] + 0.02
        val outBpm600 = HashMap<Int, DoubleArray>()
        assertTrue(motion600.sampleTrails(t600, listOf(0, 1), 600.0, "bpm", outBpm600))
        val pts600 = outBpm600[0]!!.size / 2
        assertTrue(pts600 > 400, "600 BPM adaptive mode should produce >400 pts over 0.74s, got $pts600")

        val outFixed600 = HashMap<Int, DoubleArray>()
        assertTrue(motion600.sampleTrails(t600, listOf(0, 1), 600.0, "fixed", outFixed600))
        val ptsFixed = outFixed600[0]!!.size / 2
        assertTrue(ptsFixed in 60 until 90, "fixed mode should stay near ~74 pts, got $ptsFixed")

        val json1000 = """
            {
              "settings": { "bpm": 1000, "countdownTicks": 4, "separateCountdownTime": false, "pitch": 100 },
              "angleData": [$angles]
            }
        """.trimIndent()
        val (_, chart1000, motion1000) = buildChartMotion(json1000)
        val t1000 = chart1000.tileStartTimes[20] + 0.01
        val out1000 = HashMap<Int, DoubleArray>()
        assertTrue(motion1000.sampleTrails(t1000, listOf(0, 1), 1000.0, "bpm", out1000))
        val pts1000 = out1000[0]!!.size / 2
        assertTrue(pts1000 in 480 until 510, "1000 BPM should cap at 666 Hz (~493 pts), got $pts1000")
    }

    @Test
    fun trailHeadAlignsWithCurrentPlanetPosition() {
        val json = """
            {
              "settings": { "bpm": 300, "countdownTicks": 4, "separateCountdownTime": false, "pitch": 100 },
              "angleData": [0, 90, 0, 90, 0, 90, 0, 90, 0, 90]
            }
        """.trimIndent()
        val (_, chart, motion) = buildChartMotion(json)
        val t = chart.tileStartTimes[4] + chart.tileDurations[4] * 0.37
        val out = HashMap<Int, DoubleArray>()
        assertTrue(motion.sampleTrails(t, listOf(0, 1), 300.0, "bpm", out))

        val cur = ArrayList<PlanetState>(2)
        motion.compute(t, chart.tileIndexAt(t), cur)
        for (p in cur) {
            val xy = out[p.id]!!
            val lastX = xy[xy.size - 2]
            val lastY = xy[xy.size - 1]
            assertTrue(abs(lastX - p.x) < 1e-9 && abs(lastY - p.y) < 1e-9, "trail head must match planet ${p.id}")
        }
    }

    @Test
    fun scaleRadiusInterpolatesSmoothlyMidTile() {
        val json = """
            {
              "settings": { "bpm": 120, "countdownTicks": 4, "separateCountdownTime": false, "pitch": 100 },
              "angleData": [0, 0, 0, 0],
              "actions": [
                { "floor": 2, "eventType": "ScaleRadius", "scale": 200 }
              ]
            }
        """.trimIndent()
        val (_, chart, motion) = buildChartMotion(json)
        val tMid = chart.tileStartTimes[1] + chart.tileDurations[1] * 0.5
        val list = ArrayList<PlanetState>(2)
        motion.compute(tMid, 1, list)
        assertEquals(2, list.size)
        val dist = hypot(list[1].x - list[0].x, list[1].y - list[0].y)
        assertTrue(abs(dist - 1.5) < 1e-6, "mid-tile orbit radius between 1.0 and 2.0 should be ~1.5, got $dist")
    }

    @Test
    fun multiPlanetReactivationDoesNotLeakStaleHistory() {
        // 2 -> 3 (floor 1..2) -> 2 (floor 3..5) -> 3 (floor 6..9)
        val json = """
            {
              "settings": { "bpm": 120, "countdownTicks": 0, "separateCountdownTime": false, "pitch": 100 },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
              "actions": [
                { "floor": 1, "eventType": "MultiPlanet", "planets": "ThreePlanets" },
                { "floor": 3, "eventType": "MultiPlanet", "planets": "TwoPlanets" },
                { "floor": 6, "eventType": "MultiPlanet", "planets": "ThreePlanets" }
              ]
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        player.start(manual = false)

        // Step frame-by-frame across the 2 -> 3 -> 2 -> 3 transitions
        val dt = 0.016
        var t = 0.0
        val targetEnd = player.chart.tileStartTimes[7] + 0.1
        while (t < targetEnd) {
            t += dt
            player.update(dt, t + player.chart.timeOrigin())
        }
        val snap = player.snapshot(dt)
        val thirdPlanetTrail = snap.trails[2]!!
        assertTrue(thirdPlanetTrail.size >= 4)
        // At floor 7, tileX >= 7.0; if stale positions from floor 1..2 leaked, minX would be < 4.0
        var minX = Double.POSITIVE_INFINITY
        for (i in thirdPlanetTrail.indices step 2) {
            if (thirdPlanetTrail[i] < minX) minX = thirdPlanetTrail[i]
        }
        assertTrue(minX > 4.5, "reactivated planet 2 must not retain stale x=$minX from floor 1..2")
    }
}
