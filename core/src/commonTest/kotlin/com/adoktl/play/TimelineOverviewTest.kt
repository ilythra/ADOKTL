package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimelineOverviewTest {

    @Test
    fun buildExtractsFourSortedLanesAndVisibleRange() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "trackColor": "debb7b",
                "secondaryTrackColor": "ffffff",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0],
              "actions": [
                { "floor": 1, "eventType": "SetSpeed", "speedType": "Multiplier", "bpmMultiplier": 1.5 },
                { "floor": 2, "eventType": "MoveCamera", "duration": 2, "position": [2, 1], "ease": "Linear" },
                { "floor": 3, "eventType": "MoveTrack", "startTile": [3, "ThisTile"], "endTile": [3, "ThisTile"], "duration": 1, "positionOffset": [0, 1], "ease": "Linear" },
                { "floor": 4, "eventType": "Flash", "duration": 1, "plane": "Foreground", "startColor": "ffffff", "startOpacity": 50, "endColor": "ffffff", "endOpacity": 0, "ease": "Linear" }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val overview = TimelineOverview.build(level, chart)

        assertTrue(overview.totalDuration > 0.0)
        assertEquals(chart.count, overview.tileCount)
        assertEquals(4, overview.clips.size)

        val lanes = overview.clips.map { it.lane }.toSet()
        assertTrue(TimelineOverview.LANE_FLOW in lanes)
        assertTrue(TimelineOverview.LANE_CAMERA in lanes)
        assertTrue(TimelineOverview.LANE_TRACK in lanes)
        assertTrue(TimelineOverview.LANE_FX in lanes)

        for (i in 1 until overview.clips.size) {
            assertTrue(overview.clips[i].startTime >= overview.clips[i - 1].startTime)
        }

        val moveTrackClip = overview.clips.first { it.eventType == "MoveTrack" }
        val flashClip = overview.clips.first { it.eventType == "Flash" }
        val midRange = overview.visibleClipRange(
            moveTrackClip.startTime - 0.05,
            flashClip.startTime + 0.05
        )
        val midTypes = midRange.map { overview.clips[it].eventType }
        assertTrue("MoveTrack" in midTypes, "Expected MoveTrack in visible range, got $midTypes")
        assertTrue("Flash" in midTypes, "Expected Flash in visible range, got $midTypes")
    }

    @Test
    fun seekToLevelTimeUpdatesTilePlanetsAndCameraPosition() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "trackColor": "debb7b",
                "secondaryTrackColor": "ffffff",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        assertEquals(PlayState.IDLE, player.state)

        // At 120 BPM, each 180deg advance takes 0.5s -> floor 5 is around 2.5s -> x around 5.0
        val targetTime = player.chart.tileStartTimes[5]
        player.seekToLevelTime(targetTime)
        val snap = player.snapshot(0.016)

        assertEquals(5, player.currentTile)
        assertEquals(PlayState.IDLE, player.state)
        assertTrue(
            abs(snap.camera.x - player.chart.tileX[5]) < 1.5,
            "Expected camera X near tile 5 (${player.chart.tileX[5]}), got ${snap.camera.x}"
        )
        assertTrue(abs(snap.camera.y - player.chart.tileY[5]) < 1.5)
    }

    @Test
    fun overlappingEventsStackOntoSeparateSubRows() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "trackColor": "debb7b",
                "secondaryTrackColor": "ffffff",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0],
              "actions": [
                { "floor": 1, "eventType": "MoveTrack", "duration": 2, "startTile": [0, "ThisTile"], "endTile": [0, "ThisTile"] },
                { "floor": 1, "eventType": "MoveTrack", "duration": 2, "startTile": [1, "ThisTile"], "endTile": [1, "ThisTile"] },
                { "floor": 2, "eventType": "MoveTrack", "duration": 1, "startTile": [2, "ThisTile"], "endTile": [2, "ThisTile"] },
                { "floor": 3, "eventType": "Flash", "duration": 1 },
                { "floor": 3, "eventType": "SetFilter", "filter": "Grayscale" },
                { "floor": 3, "eventType": "MoveDecorations", "duration": 1.5, "tag": "a" },
                { "floor": 6, "eventType": "MoveTrack", "duration": 1, "startTile": [6, "ThisTile"], "endTile": [6, "ThisTile"] }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val overview = TimelineOverview.build(level, chart)

        // MoveTrack at floor 1 (0.5..1.5), floor 1 (0.5..1.5), floor 2 (1.0..1.5) all overlap -> 3 sub-rows on Track
        assertEquals(3, overview.laneRowCounts[TimelineOverview.LANE_TRACK])
        val floor1And2Moves = overview.clips.filter { it.lane == TimelineOverview.LANE_TRACK && it.floor <= 2 }
        assertEquals(setOf(0, 1, 2), floor1And2Moves.map { it.subRow }.toSet())

        // Non-overlapping MoveTrack at floor 6 reuses subRow 0
        val floor6Move = overview.clips.first { it.lane == TimelineOverview.LANE_TRACK && it.floor == 6 }
        assertEquals(0, floor6Move.subRow)

        // 3 FX events starting simultaneously at floor 3 stack into subRows 0, 1, 2
        assertEquals(3, overview.laneRowCounts[TimelineOverview.LANE_FX])
        val fxFloor3 = overview.clips.filter { it.lane == TimelineOverview.LANE_FX && it.floor == 3 }
        assertEquals(setOf(0, 1, 2), fxFloor3.map { it.subRow }.toSet())
    }

    @Test
    fun timelineOverviewMatchesCameraAngleOffsetWithPitchAndRepeatEvents() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 200,
                "trackColor": "debb7b",
                "secondaryTrackColor": "ffffff",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "MoveCamera",
                  "duration": 1,
                  "angleOffset": 90,
                  "position": [1, 0],
                  "eventTag": "camPulse"
                },
                {
                  "floor": 1,
                  "eventType": "RepeatEvents",
                  "repeatType": "Beat",
                  "repetitions": 2,
                  "interval": 2,
                  "tag": "camPulse"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val camEngineTimes = player.timeline.cameraEvents.map { it.time }
        val camTimelineClips = player.timelineOverview.clips.filter { it.eventType == "MoveCamera" }

        // 1 base + 2 repetitions = 3 MoveCamera events on both engine and timeline overview
        assertEquals(3, camEngineTimes.size)
        assertEquals(3, camTimelineClips.size)
        // At 120 BPM & pitch 200%, 1 beat = 0.25s -> +90deg = +0.125s, +2 beats = +0.5s, +4 beats = +1.0s past tileStartTimes[1].
        val tFloor1 = player.chart.tileStartTimes[1]
        val pitchedBeat = (60.0 / 120.0) / 2.0
        assertEquals(tFloor1 + 0.5 * pitchedBeat, camTimelineClips[0].startTime, 1e-6)
        assertEquals(tFloor1 + 2.5 * pitchedBeat, camTimelineClips[1].startTime, 1e-6)
        assertEquals(tFloor1 + 4.5 * pitchedBeat, camTimelineClips[2].startTime, 1e-6)
        for (i in camEngineTimes.indices) {
            assertEquals(
                camEngineTimes[i],
                camTimelineClips[i].startTime,
                1e-9,
                "Timeline clip[$i] startTime must match CameraController trigger time exactly"
            )
        }
    }

    @Test
    fun timelineOverviewAndManagersSortOutOfOrderFloorsAndNegativeAngleOffsets() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 200
              },
              "angleData": [0, 0, 0, 0, 0],
              "actions": [
                { "floor": 3, "eventType": "MoveCamera", "duration": 0, "angleOffset": 0, "position": [3, 0] },
                { "floor": 1, "eventType": "MoveCamera", "duration": 0, "angleOffset": 0, "position": [1, 0] },
                { "floor": 4, "eventType": "MoveCamera", "duration": 0, "angleOffset": -720, "position": [0, 0] },
                { "floor": 2, "eventType": "Flash", "duration": 1, "angleOffset": 0 },
                { "floor": 2, "eventType": "Flash", "duration": 0, "angleOffset": -360 }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val camTimes = player.timeline.cameraEvents.map { it.time }
        for (i in 1 until camTimes.size) {
            assertTrue(camTimes[i] >= camTimes[i - 1], "cameraEvents out of order: $camTimes")
        }
        val clipTimes = player.timelineOverview.clips.map { it.startTime }
        for (i in 1 until clipTimes.size) {
            assertTrue(clipTimes[i] >= clipTimes[i - 1], "overview clips out of order: $clipTimes")
        }
    }
}
