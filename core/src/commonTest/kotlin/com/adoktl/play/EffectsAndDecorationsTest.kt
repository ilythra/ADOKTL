package com.adoktl.play

import com.adoktl.level.LevelParser
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EffectsAndDecorationsTest {

    @Test
    fun decorationTimelineAndPoseHandleAddMoveRepeatCameraAndDepthOrder() {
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
              "decorations": [
                {
                  "floor": 1,
                  "eventType": "AddDecoration",
                  "decorationImage": "bg.png",
                  "position": [2, 1],
                  "relativeTo": "Tile",
                  "scale": [100, 100],
                  "depth": 3,
                  "tag": "mover",
                  "color": "ffffff",
                  "opacity": 100,
                  "blendMode": "Screen",
                  "maskingType": "VisibleInsideMask"
                },
                {
                  "floor": 1,
                  "eventType": "AddDecoration",
                  "decorationImage": "mask.png",
                  "position": [0, 0],
                  "relativeTo": "Global",
                  "depth": 0,
                  "maskingType": "Mask",
                  "useMaskingDepth": true,
                  "maskingFrontDepth": 0,
                  "maskingBackDepth": 5
                },
                {
                  "floor": 0,
                  "eventType": "AddText",
                  "decText": "Ready",
                  "position": [0, 2],
                  "relativeTo": "Camera",
                  "depth": -4,
                  "tag": "hud",
                  "color": "ffffff",
                  "opacity": 100
                }
              ],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "MoveDecorations",
                  "duration": 1,
                  "tag": "mover",
                  "positionOffset": [4, 0],
                  "ease": "Linear"
                },
                {
                  "floor": 1,
                  "eventType": "MoveDecorations",
                  "angleOffset": 90,
                  "duration": 1,
                  "tag": "mover",
                  "positionOffset": [null, 3],
                  "ease": "Linear"
                },
                {
                  "floor": 2,
                  "eventType": "SetText",
                  "tag": "hud",
                  "decText": "Go!"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val snapStart = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        // Camera decoration ("Ready") is front (depth -4), image "mover" is back (depth 3), mask is in decorationMasks
        assertEquals(listOf("bg.png", "mask.png"), player.requiredImages)
        assertEquals(listOf("Ready", "Go!"), player.requiredTexts)
        assertEquals(1, snapStart.decorationMasks.size)
        assertEquals(1, snapStart.backDecorations.size)
        assertEquals(DecorationBlend.Screen, snapStart.backDecorations[0].blend)
        assertEquals(DecorationMasking.VisibleInsideMask, snapStart.backDecorations[0].masking)
        assertEquals(1, snapStart.frontDecorations.size)
        assertEquals(DecorationKind.Text, snapStart.frontDecorations[0].kind)
        assertEquals(0, snapStart.frontDecorations[0].textIndex)

        // Wait past floor 1 + countdown + both 1-beat tweens
        val tEnd = player.chart.tileStartTimes[2] + 1.0
        player.seekToLevelTime(tEnd)
        val snapEnd = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val moved = snapEnd.backDecorations.single()
        val tile1X = player.chart.tileX[1]
        val tile1Y = player.chart.tileY[1]
        assertEquals(tile1X + 6.0, moved.x, 1e-3, "Null X offset leaves X move running to 2+4=6 relative to tile")
        assertEquals(tile1Y + 4.0, moved.y, 1e-3, "Second MoveDecorations adds +3 onto starting Y=1")
        assertEquals(1, snapEnd.frontDecorations.single().textIndex, "SetText should switch textIndex to 'Go!'")
    }

    @Test
    fun screenTimelineHandlesFlashLegacyModeBloomTileScrollFrameRateAndShake() {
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
                "backgroundColor": "112233",
                "legacyFlash": false
              },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "CustomBackground",
                  "color": "224466",
                  "bgImage": "sky.png",
                  "bgDisplayMode": "Tiled",
                  "loopBG": true,
                  "scalingRatio": 150,
                  "parallax": [50, 25]
                },
                {
                  "floor": 1,
                  "eventType": "Flash",
                  "duration": 1,
                  "plane": "Foreground",
                  "startColor": "ffffff",
                  "startOpacity": 100,
                  "endColor": "ffffff",
                  "endOpacity": 0,
                  "ease": "Linear"
                },
                {
                  "floor": 2,
                  "eventType": "Bloom",
                  "enabled": true,
                  "threshold": 40,
                  "intensity": 200,
                  "color": "ff8844",
                  "duration": 1,
                  "ease": "Linear"
                },
                {
                  "floor": 2,
                  "eventType": "HallOfMirrors",
                  "enabled": true
                },
                {
                  "floor": 2,
                  "eventType": "ScreenTile",
                  "tile": [2, 3],
                  "duration": 0
                },
                {
                  "floor": 2,
                  "eventType": "ScreenScroll",
                  "scroll": [100, -50]
                },
                {
                  "floor": 3,
                  "eventType": "ScreenScroll",
                  "scroll": [0, 0]
                },
                {
                  "floor": 4,
                  "eventType": "ScreenScroll",
                  "scroll": [50, 0]
                },
                {
                  "floor": 2,
                  "eventType": "SetFrameRate",
                  "enabled": true,
                  "frameRate": 10
                },
                {
                  "floor": 2,
                  "eventType": "ShakeScreen",
                  "duration": 1,
                  "strength": 100,
                  "intensity": 100,
                  "fadeOut": true
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val images = ArrayList<String>()
        val st = ScreenTimeline.build(level, chart, images)
        assertEquals(listOf("sky.png"), images)
        assertTrue(st.usesBloom)
        assertTrue(st.usesHallOfMirrors)

        // At 120 BPM (0.5s/beat): compute actual chart tileStartTimes dynamically
        val t1 = chart.tileStartTimes[1]
        val t2 = chart.tileStartTimes[2]
        val t3 = chart.tileStartTimes[3]
        val t4 = chart.tileStartTimes[4]
        val atMid1 = st.evaluate(t1 + 0.25)
        assertEquals(0xFF224466.toInt(), atMid1.background.color)
        assertTrue(atMid1.background.tiled)
        assertTrue(atMid1.background.loop)
        assertEquals(1.5f, atMid1.background.scale, 1e-4f)
        assertEquals(0.5f, atMid1.background.parallaxX, 1e-4f)
        assertEquals(0.5f, ColorUtil.alpha(atMid1.flashFront), 0.02f)
        assertEquals(0f, ColorUtil.alpha(atMid1.flashBack), 1e-4f)

        val atMid2 = st.evaluate(t2 + 0.25)
        assertTrue(atMid2.bloom)
        assertTrue(atMid2.hallOfMirrors)
        assertEquals(2f, atMid2.tileX, 1e-4f)
        assertEquals(3f, atMid2.tileY, 1e-4f)
        assertTrue(atMid2.scroll)
        assertEquals(0.25f, atMid2.scrollX, 1e-3f)
        assertEquals(-0.125f, atMid2.scrollY, 1e-3f)
        assertTrue(abs(atMid2.shakeX) > 0f || abs(atMid2.shakeY) > 0f)

        // ScreenScroll disabled at t3 and re-enabled at t4 resets offset to 0 at t4!
        val atT4 = st.evaluate(t4)
        assertTrue(atT4.scroll)
        assertEquals(0f, atT4.scrollX, 1e-4f)
        val atT4Half = st.evaluate(t4 + 0.5)
        assertEquals(0.25f, atT4Half.scrollX, 1e-3f)

        // SetFrameRate = 10 fps -> 0.1s quantization starting from t2
        assertEquals(t2 + 0.1, st.frameTime(t2 + 0.14), 1e-4)
        assertEquals(t2 + 0.1, st.frameTime(t2 + 0.19), 1e-4)
        assertEquals(t2 + 0.2, st.frameTime(t2 + 0.21), 1e-4)
    }

    @Test
    fun filterTimelineOrdersLegacyAndAdvancedFiltersWithDisableOthers() {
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
              "angleData": [0, 0, 0, 0, 0, 0],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "SetFilter",
                  "filter": "Grayscale",
                  "enabled": true,
                  "intensity": 50,
                  "duration": 1,
                  "ease": "Linear"
                },
                {
                  "floor": 1,
                  "eventType": "SetFilter",
                  "filter": "Contrast",
                  "enabled": true,
                  "intensity": 100
                },
                {
                  "floor": 2,
                  "eventType": "SetFilter",
                  "filter": "Sepia",
                  "enabled": true,
                  "intensity": 80,
                  "disableOthers": true
                },
                {
                  "floor": 1,
                  "eventType": "SetFilterAdvanced",
                  "filter": "CameraFilterPack_Color_RGB",
                  "plane": "Background",
                  "enabled": true,
                  "duration": 0,
                  "filterProperties": {
                    "filter_ColorR": 25,
                    "filter_ColorG": -10,
                    "filter_ColorB": 0
                  }
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val ft = FilterTimeline.build(level, chart)
        assertTrue(ft.hasAnyFilters)

        val fg = ArrayList<FilterRenderSlot>()
        val bg = ArrayList<FilterRenderSlot>()
        val t1 = chart.tileStartTimes[1]
        val t2 = chart.tileStartTimes[2]
        // At t = t1 + 0.25s (tween 1 beat = 0.5s -> midpoint between default 0.0 and 0.5 -> Grayscale intensity = 0.25)
        ft.evaluateForeground(t1 + 0.25, fg)
        ft.evaluateBackground(t1 + 0.25, bg)

        val gs = fg.firstOrNull { it.name == "Grayscale" }
        val ct = fg.firstOrNull { it.name == "Contrast" }
        assertTrue(gs != null)
        assertTrue(ct != null)
        // Contrast must appear after Grayscale per FOREGROUND_ORDER
        assertTrue(fg.indexOf(gs) < fg.indexOf(ct))
        assertEquals(0.25f, gs.intensity, 0.02f)

        // ScreenTile -> Bloom -> ScreenScroll sentinel slots are always emitted in FOREGROUND_ORDER
        val stIdx = fg.indexOfFirst { it.kind == FilterSlotKind.ScreenTile }
        val blIdx = fg.indexOfFirst { it.kind == FilterSlotKind.Bloom }
        val scIdx = fg.indexOfFirst { it.kind == FilterSlotKind.ScreenScroll }
        assertTrue(stIdx in 0 until blIdx)
        assertTrue(blIdx in 0 until scIdx)

        val rgbBg = bg.single()
        assertEquals("CameraFilterPack_Color_RGB", rgbBg.name)
        assertEquals(0.25f, rgbBg.fields["ColorR"]?.get(0) ?: 0f, 1e-4f)
        assertEquals(-0.1f, rgbBg.fields["ColorG"]?.get(0) ?: 0f, 1e-4f)

        // At t = t2 (tile 2), Sepia enables with disableOthers = true, shutting off Grayscale & Contrast
        ft.evaluateForeground(t2 + 0.05, fg)
        assertFalse(fg.any { it.name == "Grayscale" })
        assertFalse(fg.any { it.name == "Contrast" })
        assertTrue(fg.any { it.name == "Sepia" })
    }

    @Test
    fun decorationPoseHandlesLongTileUnitsOriginalSizeCameraPivotAndSyncFloorDepth() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "tileShape": "Long",
                "trackColor": "debb7b",
                "secondaryTrackColor": "ffffff",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 0,
                  "eventType": "AddDecoration",
                  "decorationImage": "sprite.png",
                  "originalSize": [300, 150],
                  "cropPivotOffset": [75, 0],
                  "pivotOffset": [0, 0],
                  "position": [1, 2],
                  "relativeTo": "Tile",
                  "depth": 4,
                  "syncFloorDepth": true
                },
                {
                  "floor": 0,
                  "eventType": "AddDecoration",
                  "decorationImage": "cam_ui.png",
                  "position": [0, 0],
                  "pivotOffset": [3, 0],
                  "relativeTo": "Camera",
                  "depth": -2
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val snap = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)

        // syncFloorDepth forces item into frontDecorations at depth = 0 regardless of depth = 4
        val floorSync = snap.frontDecorations.first { it.imageIndex == 0 }
        assertEquals(0, floorSync.depth)
        assertEquals(0, floorSync.origImageIndex)
        assertEquals(300f, floorSync.origWidth, 1e-4f)
        assertEquals(150f, floorSync.origHeight, 1e-4f)
        // cropPivotOffset [75, 0] in Long tile (150 px/unit) shifts center by +0.5 world units on X
        assertEquals(1.0 + 0.5, floorSync.x, 1e-3)
        assertEquals(2.0, floorSync.y, 1e-3)

        // Camera placement applies screen (3/20 * camW) PLUS scaled pivot world offset (3 / 1.5 = 2.0)
        val camDeco = snap.frontDecorations.first { it.imageIndex == 1 }
        val camW = snap.camera.baseFrustumSize * (snap.camera.zoom / 100.0) * snap.camera.pulse * (16.0 / 9.0)
        val expectedScreenX = snap.camera.x + (3.0 / 20.0) * camW
        assertEquals(expectedScreenX + 2.0, camDeco.x, 1e-3)
    }

    @Test
    fun chartAppendsTrailingDestinationTileAndSupportsObjectDecorations() {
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
              "angleData": [0, 0, 90],
              "decorations": [
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Floor",
                  "tag": "fakeTile",
                  "position": [0, -2],
                  "relativeTo": "Global",
                  "depth": 2,
                  "trackAngle": 90,
                  "trackStyle": "Neon",
                  "trackColor": "00ff00",
                  "trackOpacity": 80
                },
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Planet",
                  "tag": "fakePlanet",
                  "position": [2, 0],
                  "relativeTo": "Global",
                  "depth": -3,
                  "planetColorType": "Custom",
                  "planetColor": "ff0000"
                }
              ],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "SetObject",
                  "tag": "fakeTile",
                  "trackStyle": "Basic",
                  "trackColor": "0000ff",
                  "trackOpacity": 50,
                  "duration": 0
                },
                {
                  "floor": 1,
                  "eventType": "SetObject",
                  "tag": "fakePlanet",
                  "planetColor": "00ffff",
                  "duration": 0
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        // 3 angleData entries produce 4 tiles: tiles 0, 1, 2 plus trailing tile 3!
        assertEquals(4, player.chart.count)
        assertEquals(2.0, player.chart.tileX[3], 1e-4)
        assertEquals(1.0, player.chart.tileY[3], 1e-4)
        val icons = FloorIconResolver.resolve(level, player.chart)
        assertEquals(1, icons[3].type, "End icon must sit on appended trailing tile")

        val s0 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val floor0 = s0.backDecorations.single { it.kind == DecorationKind.Floor }
        assertEquals("Neon", floor0.floorRender?.style)
        assertEquals(0.8f, floor0.a, 0.01f)
        val planet0 = s0.frontDecorations.single { it.kind == DecorationKind.Planet }
        assertEquals(1f, planet0.r, 0.02f)
        assertEquals(0f, planet0.g, 0.02f)

        player.seekToLevelTime(player.chart.tileStartTimes[1] + 0.05)
        val s1 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val floor1 = s1.backDecorations.single { it.kind == DecorationKind.Floor }
        assertEquals("Basic", floor1.floorRender?.style)
        assertEquals(0.5f, floor1.a, 0.01f)
        val planet1 = s1.frontDecorations.single { it.kind == DecorationKind.Planet }
        assertEquals(0f, planet1.r, 0.02f)
        assertEquals(1f, planet1.g, 0.02f)
        assertEquals(1f, planet1.b, 0.02f)
    }

    @Test
    fun setFilterAdvancedParsesStringFilterProperties() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100
              },
              "angleData": [0, 0, 0],
              "actions": [
                {
                  "floor": 0,
                  "eventType": "SetFilterAdvanced",
                  "filter": "CameraFilterPack_Pixel_Pixelisation",
                  "enabled": true,
                  "disableOthers": false,
                  "duration": 0,
                  "ease": "Linear",
                  "targetType": "Camera",
                  "plane": "Foreground",
                  "filterProperties": "\"filter__Pixelisation\": 60, \"filter__SizeX\": 500, \"filter__SizeY\": 888.8889 "
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val snap = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val slot = snap.foregroundFilters.single { it.name == "CameraFilterPack_Pixel_Pixelisation" }
        assertEquals(0.6f, slot.fields["_Pixelisation"]?.get(0) ?: -1f, 1e-4f)
        assertEquals(5.0f, slot.fields["_SizeX"]?.get(0) ?: -1f, 1e-4f)
        assertEquals(8.888889f, slot.fields["_SizeY"]?.get(0) ?: -1f, 1e-4f)
    }

    @Test
    fun setFilterAdvancedSupportsTopLevelFieldsAndSkipsDecorationTargets() {
        val json = """
            {
              "settings": { "bpm": 120, "countdownTicks": 0, "pitch": 100 },
              "angleData": [0, 0, 0],
              "actions": [
                {
                  "floor": 0,
                  "eventType": "SetFilterAdvanced",
                  "filter": "CameraFilterPack_Color_Contrast",
                  "enabled": true,
                  "targetType": "Camera",
                  "plane": "Foreground",
                  "filter_Contrast": 150
                },
                {
                  "floor": 0,
                  "eventType": "SetFilterAdvanced",
                  "filter": "CameraFilterPack_Color_Invert",
                  "enabled": true,
                  "targetType": "Decoration",
                  "plane": "Foreground"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val snap = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val contrast = snap.foregroundFilters.single { it.name == "CameraFilterPack_Color_Contrast" }
        assertEquals(1.5f, contrast.fields["Contrast"]?.get(0) ?: -1f, 1e-4f)
        assertTrue(snap.foregroundFilters.none { it.name == "CameraFilterPack_Color_Invert" })
    }

    @Test
    fun objectDecorationsKeepIndependentSetObjectTweensAndSyncFloorDepth() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100
              },
              "angleData": [0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Floor",
                  "tag": "objFloor",
                  "syncFloorDepth": true,
                  "trackAngle": 0,
                  "trackColor": "ff0000",
                  "trackOpacity": 100
                },
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": 1,
                  "planetColorType": "Custom",
                  "planetColor": "00ff00",
                  "trackOpacity": 0,
                  "tag": "objPlanet"
                },
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": 2,
                  "tag": "objBubble"
                }
              ],
              "actions": [
                {
                  "floor": 0,
                  "eventType": "SetObject",
                  "tag": "objFloor",
                  "duration": 2,
                  "trackAngle": 90,
                  "ease": "Linear"
                },
                {
                  "floor": 0,
                  "eventType": "SetObject",
                  "tag": "objFloor",
                  "duration": 0,
                  "angleOffset": 90,
                  "trackColor": "0000ff",
                  "ease": "Linear"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        // At 120 BPM, 1 beat = 0.5s. duration=2 => 1.0s; angleOffset=90 => 0.25s.
        // At t = 0.5s: trackAngle should be mid-tween at 45 deg (not killed by the t=0.25s trackColor SetObject).
        player.seekToLevelTime(0.5)
        val snap = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val allDecos = snap.backDecorations + snap.frontDecorations

        val floorDeco = allDecos.single { it.kind == DecorationKind.Floor }
        assertTrue(floorDeco.syncFloorDepth)
        val floorObj = floorDeco.floorRender!!
        // FloorObjectRender.angle stores (180 - trackAngle); mid-tween trackAngle=45 => 135.
        assertEquals(135.0, floorObj.angle, 1e-2)
        assertEquals(0xFF0000FF.toInt(), floorObj.color)

        val planetDeco = allDecos.single { it.kind == DecorationKind.Planet }
        assertEquals(1f, planetDeco.a, 1e-4f, "Planet object decorations must ignore trackOpacity=0")
        assertEquals(1f, planetDeco.g, 1e-4f)
        assertEquals(0f, planetDeco.r, 1e-4f)
        assertEquals(2, allDecos.size, "PlayerBubble (objectType=2) should be skipped")
    }

    @Test
    fun decorationsMatchOfficialCameraMoveScaleMultiplierAndObjectRules() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "tileShape": "Long"
              },
              "angleData": [0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 0,
                  "eventType": "AddDecoration",
                  "decorationImage": "ui.png",
                  "position": [0, 0],
                  "pivotOffset": [2, 0],
                  "scale": [100, 100],
                  "scaleMultiplier": 2,
                  "relativeTo": "Camera",
                  "depth": -1,
                  "tag": "camMove"
                },
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Floor",
                  "trackType": "Midspin",
                  "trackIcon": "Snail",
                  "trackIconFlipped": true,
                  "trackOpacity": 75,
                  "tag": "objMid"
                },
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Planet",
                  "planetColorType": "Custom",
                  "planetColor": "00ff0080",
                  "tag": "objAlphaPlanet"
                }
              ],
              "actions": [
                {
                  "floor": 0,
                  "eventType": "MoveDecorations",
                  "duration": 0,
                  "tag": "camMove",
                  "positionOffset": [2, 0]
                },
                {
                  "floor": 0,
                  "eventType": "MoveDecorations",
                  "duration": 0,
                  "tag": "objMid objAlphaPlanet",
                  "color": "00000000"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        player.seekToLevelTime(0.1)
        val snap = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val allDecos = snap.backDecorations + snap.frontDecorations

        val camDeco = allDecos.single { it.kind == DecorationKind.Image }
        val camW = snap.camera.baseFrustumSize * (snap.camera.zoom / 100.0) * snap.camera.pulse * (16.0 / 9.0)
        // MoveDecorations positionOffset [2, 0] in Long tile multiplies by tileSize=1.5 -> 3.0; plus Add* pivot 2.0 = 5.0
        // World pivot offset includes scaleMultiplier=2: (2.0 / 1.5) * 2 = 8/3
        val expectedX = snap.camera.x + (5.0 / 20.0) * camW + (2.0 / 1.5) * 2.0
        assertEquals(expectedX, camDeco.x, 1e-3)

        val floorDeco = allDecos.single { it.kind == DecorationKind.Floor }
        // MoveDecorations.color="00000000" must not override Floor trackOpacity=75%
        assertEquals(0.75f, floorDeco.a, 1e-3f)
        assertTrue(floorDeco.floorRender!!.midspin)
        assertTrue(floorDeco.floorRender!!.iconScale < 0f, "trackIconFlipped should negate iconScale")

        val planetDeco = allDecos.single { it.kind == DecorationKind.Planet }
        // Custom planet preserves its 0x80 alpha (~0.5) and ignores MoveDecorations.color="00000000"
        assertEquals(1f, planetDeco.g, 1e-3f)
        assertEquals(128f / 255f, planetDeco.a, 1e-2f)
    }

    @Test
    fun objectFloorPreservesRgbaTrackColorAlphaAndTrackGlow() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "tileShape": "Long"
              },
              "angleData": [0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Floor",
                  "trackStyle": "Minimal",
                  "trackColor": "0000006f",
                  "trackOpacity": 100,
                  "depth": 0,
                  "tag": "fadeObj"
                },
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Floor",
                  "trackStyle": "Gems",
                  "trackColor": "ffffffff",
                  "trackOpacity": 600,
                  "trackGlowEnabled": true,
                  "trackGlowColor": "c7c7c7ff",
                  "depth": 1,
                  "tag": "glowObj"
                }
              ],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "SetObject",
                  "duration": 1,
                  "tag": "fadeObj",
                  "trackColor": "ffffff00"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val t1 = player.chart.tileStartTimes[1]

        // Before floor 1: fadeObj has 0x6f alpha; glowObj clamps tile a=1f but preserves rawOpacity=6f and glow
        player.seekToLevelTime(t1 - 0.1)
        val s0 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val decos0 = s0.backDecorations + s0.frontDecorations
        val fade0 = decos0.single { it.depth == 0 }
        assertEquals(0x6f / 255f, fade0.a, 1e-2f)
        assertEquals(0x6f / 255f, fade0.floorRender!!.colorAlpha, 1e-2f)

        val glow0 = decos0.single { it.depth == 1 }
        assertEquals(1f, glow0.a, 1e-3f)
        assertEquals(6f, glow0.rawOpacity, 1e-3f)
        assertTrue(glow0.floorRender!!.glowEnabled)
        assertEquals(0xFFC7C7C7.toInt(), glow0.floorRender!!.glowColor)

        // Mid-fade on floor 1 (duration 1 beat = 0.5s, from t1 to t1+0.5s): ~half of 0x6f
        player.seekToLevelTime(t1 + 0.25)
        val sMid = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val fadeMid = (sMid.backDecorations + sMid.frontDecorations).single { it.depth == 0 }
        assertEquals((0x6f / 255f) * 0.5f, fadeMid.a, 0.03f)

        // After fade-out to ffffff00 (t1+0.6s): fadeObj has alpha 0 and is omitted from rendered decorations
        player.seekToLevelTime(t1 + 0.6)
        val sEnd = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val decosEnd = sEnd.backDecorations + sEnd.frontDecorations
        assertTrue(decosEnd.none { it.depth == 0 }, "Floor faded to trackColor=ffffff00 must disappear")
    }

    @Test
    fun decorationParallaxDefaultsGlobalPlacementAndOverlappingLastPositionTween() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "bgImage": "sky.png",
                "relativeTo": "Global",
                "position": [10, 4]
              },
              "angleData": [0, 0, 0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 4,
                  "eventType": "AddDecoration",
                  "decorationImage": "layer.png",
                  "position": [2, 0],
                  "parallax": [50, 50],
                  "parallaxOffset": [1, 0],
                  "depth": 2,
                  "tag": "pLayer"
                },
                {
                  "floor": 0,
                  "eventType": "AddDecoration",
                  "decorationImage": "move.png",
                  "position": [0, 0],
                  "relativeTo": "Global",
                  "depth": 1,
                  "tag": "mover"
                }
              ],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "MoveDecorations",
                  "duration": 2,
                  "tag": "mover",
                  "positionOffset": [8, 0],
                  "ease": "Linear"
                },
                {
                  "floor": 2,
                  "eventType": "MoveDecorations",
                  "duration": 1,
                  "tag": "mover",
                  "relativeTo": "LastPosition",
                  "positionOffset": [2, 0],
                  "ease": "Linear"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val snap0 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)

        // Omitted settings.parallax must default to [100, 100] -> (1f, 1f)
        assertEquals(1f, snap0.screen.background.parallaxX, 1e-4f)
        assertEquals(1f, snap0.screen.background.parallaxY, 1e-4f)

        // Omitted relativeTo on floor 4 AddDecoration must default to Global (p0 = (2, 0), NOT tile[4] + (2, 0))
        // px = (cam.x - 2) * 0.5 + 2 + 1 = (10 - 2) * 0.5 + 2 + 1 = 7.0
        // py = (cam.y - 0) * 0.5 + 0 = 4 * 0.5 = 2.0
        val layer0 = snap0.backDecorations.single { it.depth == 2 }
        assertEquals(7.0, layer0.x, 1e-3, "Omitted relativeTo must default to Global for parallax origin")
        assertEquals(2.0, layer0.y, 1e-3)

        // Overlapping LastPosition at floor 2 (0.5s into a 1.0s move to 8.0) starts from 4.0 and moves by +2.0 -> 6.0
        player.seekToLevelTime(player.chart.tileStartTimes[3] + 0.5)
        val snapEnd = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val moved = snapEnd.backDecorations.single { it.depth == 1 }
        assertEquals(6.0, moved.x, 1e-3, "Overlapping LastPosition MoveDecorations must add offset to live tween value (4 + 2 = 6)")
    }

    @Test
    fun moveDecorationsOmittedRelativeUsesStartPosSupportsScalarVectorsAndLegacyDepthParallax() {
        val json = """
            {
              "settings": {
                "version": 10,
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100,
                "relativeTo": "Global",
                "position": [6, 0]
              },
              "angleData": [0, 0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 0,
                  "eventType": "AddDecoration",
                  "decorationImage": "plain.png",
                  "position": [1, 0],
                  "relativeTo": "Global",
                  "parallax": [0, 0],
                  "scale": 125,
                  "depth": 2,
                  "tag": "plain"
                },
                {
                  "floor": 0,
                  "eventType": "AddDecoration",
                  "decText": "legacy.png",
                  "position": [0, 0],
                  "relativeTo": "Global",
                  "depth": 50,
                  "tag": "legacy"
                }
              ],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "MoveDecorations",
                  "duration": 0,
                  "tag": "plain",
                  "positionOffset": [2, 0]
                },
                {
                  "floor": 2,
                  "eventType": "MoveDecorations",
                  "tag": "plain",
                  "positionOffset": [3, 0],
                  "scale": 150,
                  "ease": "Linear"
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        assertEquals(listOf("plain.png", "legacy.png"), player.requiredImages)

        val t2 = player.chart.tileStartTimes[2]
        // At t2 (start of second MoveDecorations with omitted duration -> defaults to 1 beat = 0.5s):
        // First MoveDecorations moved plain from startPos (1, 0) + 2 = 3.0; scalar scale 125 -> 1.25.
        player.seekToLevelTime(t2)
        val snapT2 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val plainStart = snapT2.backDecorations.single { it.depth == 2 }
        assertEquals(3.0, plainStart.x, 1e-3)
        assertEquals(1.25, plainStart.scaleX, 1e-3)
        assertEquals(1.25, plainStart.scaleY, 1e-3)

        // Legacy version < 12 with omitted parallax uses depth=50 -> 50% parallax: (cam.x=6 - 0) * 0.5 = 3.0
        val legacyItem = snapT2.backDecorations.single { it.depth == 50 }
        assertEquals(3.0, legacyItem.x, 1e-3)

        // Midway through 1-beat omitted-duration MoveDecorations (t2 + 0.25s):
        // Omitted relativeTo in MoveDecorations targets startPos (1.0) + 3.0 = 4.0 (not 3.0 + 3.0 = 6.0!),
        // so midpoint between 3.0 and 4.0 is 3.5; scale mid between 1.25 and 1.50 is 1.375.
        player.seekToLevelTime(t2 + 0.25)
        val snapMid = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val plainMid = snapMid.backDecorations.single { it.depth == 2 }
        assertEquals(3.5, plainMid.x, 1e-3)
        assertEquals(1.375, plainMid.scaleX, 1e-3)

        // After 1-beat duration completes (t2 + 0.6s): rests at startPos (1.0) + 3.0 = 4.0 and scale 1.5
        player.seekToLevelTime(t2 + 0.6)
        val snapEnd = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val plainEnd = snapEnd.backDecorations.single { it.depth == 2 }
        assertEquals(4.0, plainEnd.x, 1e-3)
        assertEquals(1.5, plainEnd.scaleX, 1e-3)
        assertEquals(1.5, plainEnd.scaleY, 1e-3)
    }

    @Test
    fun objectFloorSupportsTrackIconOutlinesGraySpeedIconBpmAndMidspinLengthAngle() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "rotation": 0,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "pitch": 100
              },
              "angleData": [0, 0, 0, 0],
              "decorations": [
                {
                  "floor": 0,
                  "eventType": "AddObject",
                  "objectType": "Floor",
                  "trackType": "Midspin",
                  "trackIcon": "Snail",
                  "trackIconOutlines": true,
                  "trackGraySetSpeedIcon": false,
                  "trackSetSpeedIconBpm": 60,
                  "tag": "spdFloor"
                }
              ],
              "actions": [
                {
                  "floor": 1,
                  "eventType": "SetObject",
                  "duration": 0,
                  "tag": "spdFloor",
                  "trackGraySetSpeedIcon": true,
                  "trackIconOutlines": false
                }
              ]
            }
        """.trimIndent()

        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)

        // At t = 0.0 (phase 0 < 1 beat at 60 BPM = 1.0s): animated Snail beat-2 (20), outlines enabled, midspin angle=-180
        val snap0 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val fl0 = snap0.frontDecorations.single { it.kind == DecorationKind.Floor }.floorRender!!
        assertEquals(-180.0, fl0.angle, 1e-4)
        assertTrue(fl0.midspin)
        assertEquals(20, fl0.iconType, "Active Snail object must animate to beat-2 frame during first half-period")
        assertTrue(fl0.iconOutline, "trackIconOutlines=true must enable floor object icon outline")

        // At t = 0.25s (< floor 1 = 0.5s): still active, mid-way through first beat -> same beat-2 frame
        // Check t = 1.25s on a clean test or verify SetObject at floor 1 (0.5s):
        player.seekToLevelTime(player.chart.tileStartTimes[1] + 0.1)
        val snap1 = player.snapshot(0.0, viewportAspect = 16.0 / 9.0)
        val fl1 = snap1.frontDecorations.single { it.kind == DecorationKind.Floor }.floorRender!!
        assertEquals(24, fl1.iconType, "SetObject trackGraySetSpeedIcon=true must switch Snail (3) to GraySnail (24)")
        assertEquals(false, fl1.iconOutline, "SetObject trackIconOutlines=false must disable floor object icon outline")
    }
}
