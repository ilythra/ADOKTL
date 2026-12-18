package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FilterAndObjectDecorationTest {

    @Test
    fun setFilterAdvancedParsesLeadingBracesFlatKeysAndDefaults() {
        val json = """
            {
              "settings": { "bpm": 120, "pitch": 100, "countdownTicks": 0 },
              "angleData": [0, 0, 0, 0],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "SetFilterAdvanced",
                  "filter": "CameraFilterPack_TV_Vignetting",
                  "enabled": true,
                  "filterProperties": "{ \"filter_Vignetting\": 55 }"
                },
                {
                  "floor": 2,
                  "eventType": "SetFilterAdvanced",
                  "filter": "CameraFilterPack_Glow_Glow",
                  "enabled": true,
                  "filter_FastFilter": 6
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val ft = FilterTimeline.build(level, chart)
        val fg = ArrayList<FilterRenderSlot>()

        ft.evaluateForeground(chart.tileStartTimes[2] + 0.05, fg)

        val vig = fg.firstOrNull { it.name == "CameraFilterPack_TV_Vignetting" }
        assertNotNull(vig)
        assertEquals(0.55f, vig.fields["Vignetting"]?.get(0) ?: -1f, 1e-4f)
        // VignettingColor must default to black (0,0,0,1), not white.
        val vigColor = vig.fields["VignettingColor"]
        if (vigColor != null) {
            assertEquals(0f, vigColor[0], 1e-4f)
            assertEquals(1f, vigColor[3], 1e-4f)
        }

        val glow = fg.firstOrNull { it.name == "CameraFilterPack_Glow_Glow" }
        assertNotNull(glow)
        // Integer fields like FastFilter are not divided by 100f.
        assertEquals(6f, glow.fields["FastFilter"]?.get(0) ?: -1f, 1e-4f)
    }

    @Test
    fun legacyForegroundOrderFollowsCameraPassOrder() {
        val json = """
            {
              "settings": { "bpm": 120, "pitch": 100, "countdownTicks": 0 },
              "angleData": [0, 0, 0, 0],
              "actions": [
                { "floor": 1, "eventType": "SetFilter", "filter": "VHS", "enabled": true, "intensity": 100 },
                { "floor": 1, "eventType": "SetFilter", "filter": "Aberration", "enabled": true, "intensity": 100 },
                { "floor": 1, "eventType": "SetFilter", "filter": "GaussianBlur", "enabled": true, "intensity": 100 }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val ft = FilterTimeline.build(level, chart)
        val fg = ArrayList<FilterRenderSlot>()
        ft.evaluateForeground(chart.tileStartTimes[1] + 0.05, fg)

        val vhsIdx = fg.indexOfFirst { it.name == "VHS" }
        val bloomIdx = fg.indexOfFirst { it.kind == FilterSlotKind.Bloom }
        val abIdx = fg.indexOfFirst { it.name == "Aberration" }
        val tileIdx = fg.indexOfFirst { it.kind == FilterSlotKind.ScreenTile }
        val scrollIdx = fg.indexOfFirst { it.kind == FilterSlotKind.ScreenScroll }
        val blurIdx = fg.indexOfFirst { it.name == "GaussianBlur" }

        assertTrue(vhsIdx in 0 until bloomIdx)
        assertTrue(bloomIdx in 0 until abIdx)
        assertTrue(abIdx in 0 until tileIdx)
        assertTrue(tileIdx in 0 until scrollIdx)
        assertTrue(scrollIdx in 0 until blurIdx)
    }

    @Test
    fun objectDecorationsSupportSameTickOrderPlanetColorTypeFloorOpacityAndPlayerBubble() {
        val json = """
            {
              "settings": { "bpm": 120, "pitch": 100, "countdownTicks": 0 },
              "angleData": [0, 0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 1,
                  "eventType": "AddObject",
                  "objectType": "Floor",
                  "tag": "objFloor",
                  "trackColorType": "Single",
                  "trackColor": "ff0000",
                  "trackIcon": "Rabbit",
                  "trackSetSpeedIconBpm": 240,
                  "trackOpacity": 100,
                  "stickToFloor": true,
                  "syncFloorDepth": true,
                  "depth": -1
                },
                {
                  "floor": 1,
                  "eventType": "AddObject",
                  "objectType": "Planet",
                  "tag": "objPlanet",
                  "planetColorType": "DefaultRed",
                  "stickToFloor": true,
                  "opacity": 100,
                  "depth": -2
                },
                {
                  "floor": 1,
                  "eventType": "AddObject",
                  "objectType": "PlayerBubble",
                  "tag": "objBubble",
                  "depth": -3
                }
              ],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "MoveTrack",
                  "startTile": [0, "ThisTile"],
                  "endTile": [0, "ThisTile"],
                  "duration": 0,
                  "opacity": 50
                },
                {
                  "floor": 2,
                  "eventType": "SetObject",
                  "tag": "objFloor",
                  "duration": 0,
                  "trackColorType": "Switch",
                  "trackColor": "00ff00",
                  "secondaryTrackColor": "0000ff",
                  "trackIcon": "Snail",
                  "trackOpacity": 50
                },
                {
                  "floor": 2,
                  "eventType": "MoveDecorations",
                  "tag": "objFloor",
                  "duration": 0,
                  "opacity": 80
                },
                {
                  "floor": 2,
                  "eventType": "SetObject",
                  "tag": "objPlanet",
                  "duration": 0,
                  "planetColorType": "Custom",
                  "planetColor": "00ff00ff"
                },
                {
                  "floor": 2,
                  "eventType": "MoveDecorations",
                  "tag": "objPlanet",
                  "duration": 0,
                  "opacity": 60
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)

        // At tile 1: stickToFloor floor opacity = 0.5 applies to BOTH Floor and Planet; PlayerBubble stays hidden.
        player.seekToLevelTime(player.chart.tileStartTimes[1] + 0.05)
        val snap1 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        assertFalse(snap1.frontDecorations.any { it.kind == DecorationKind.PlayerBubble })
        assertFalse(snap1.backDecorations.any { it.kind == DecorationKind.PlayerBubble })

        val fl1 = snap1.frontDecorations.single { it.kind == DecorationKind.Floor }
        assertTrue(fl1.syncFloorDepth)
        assertEquals(1, fl1.floor)
        assertEquals(0.5f, fl1.a, 0.02f)

        val pl1 = snap1.frontDecorations.single { it.kind == DecorationKind.Planet }
        assertEquals(DecorationPlanetLook.DefaultRed, pl1.planetLook)
        assertEquals(0.5f, pl1.a, 0.02f)

        // At tile 2: same-tick SetObject beats MoveDecorations on trackOpacity (0.5 * floorOpacity 0.5 = 0.25),
        // and SetObject updates PlanetLook from DefaultRed to Custom green with MoveDecorations opacity (0.6 * 0.5 = 0.30).
        player.seekToLevelTime(player.chart.tileStartTimes[2] + 0.05)
        val snap2 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)

        val fl2 = snap2.frontDecorations.single { it.kind == DecorationKind.Floor }
        assertEquals(0.25f, fl2.a, 0.02f)

        val pl2 = snap2.frontDecorations.single { it.kind == DecorationKind.Planet }
        assertEquals(DecorationPlanetLook.Custom, pl2.planetLook)
        assertTrue(abs(pl2.g - 1f) < 0.02f && pl2.r < 0.02f)
        assertEquals(0.30f, pl2.a, 0.02f)
    }

    @Test
    fun negativeContrastIntensityEvaluatesToNegativeContrastFactor() {
        val json = """
            {
              "settings": { "bpm": 120, "pitch": 100, "countdownTicks": 0 },
              "angleData": [0, 0, 0],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "SetFilter",
                  "filter": "Contrast",
                  "enabled": true,
                  "intensity": -200,
                  "duration": 0
                }
              ]
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val ft = FilterTimeline.build(level, chart)
        val fg = ArrayList<FilterRenderSlot>()
        ft.evaluateForeground(chart.tileStartTimes[1] + 0.05, fg)
        val contrast = fg.single { it.name == "Contrast" }
        assertEquals(-1.0f, contrast.fields["Contrast"]?.get(0) ?: 0f, 1e-4f)
    }
}
